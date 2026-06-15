package dev.drift.data.pricing

import dev.drift.config.ConfigManager
import dev.drift.util.CoinFormat

/**
 * Absolute coin limits: decline below [minAcceptAnchorCoins], cap first/max offers at [maxPayCoins].
 */
object OfferValueBounds {
    sealed class Result {
        data class Accepted(val bundle: BundleOfferResult) : Result()
        data class TooLow(
            val anchor: Double,
            val minCoins: Long,
        ) : Result()
    }

    fun minCoins(): Long = ConfigManager.config.lowball.minAcceptAnchorCoins

    fun maxPayCoins(): Long = ConfigManager.config.lowball.maxPayCoins

    fun isEnabled(): Boolean = minCoins() > 0L || maxPayCoins() > 0L

    fun apply(bundle: BundleOfferResult): Result {
        val min = minCoins()
        if (min > 0L && bundle.totalAnchor < min) {
            return Result.TooLow(bundle.totalAnchor, min)
        }
        return Result.Accepted(capOffers(bundle))
    }

    fun capOffers(bundle: BundleOfferResult): BundleOfferResult {
        val max = maxPayCoins()
        if (max <= 0L) return bundle
        val cap = max.toDouble()
        val first = CoinFormat.roundTradePrice(bundle.totalFirstOffer.coerceAtMost(cap))
        val maxOffer = CoinFormat.roundTradePrice(bundle.totalMaxOffer.coerceAtMost(cap)).coerceAtLeast(first)
        if (first == bundle.totalFirstOffer && maxOffer == bundle.totalMaxOffer) return bundle
        return bundle.copy(
            totalFirstOffer = first,
            totalMaxOffer = maxOffer,
        )
    }

    fun declineChatLine(anchor: Double, min: Long): String {
        val template = ConfigManager.config.lowball.belowMinDeclineTemplate
        return template
            .replace("{anchor}", CoinFormat.formatPlain(anchor), ignoreCase = false)
            .replace("{min}", CoinFormat.formatPlain(min.toDouble()), ignoreCase = false)
    }

    fun formatRange(): String {
        val min = minCoins()
        val max = maxPayCoins()
        val minStr = if (min > 0L) CoinFormat.formatPlain(min.toDouble()) else "off"
        val maxStr = if (max > 0L) CoinFormat.formatPlain(max.toDouble()) else "off"
        return "$minStr – $maxStr"
    }
}
