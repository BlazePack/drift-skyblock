package dev.drift.features.trading

import dev.drift.data.pricing.AnchorPriceService
import dev.drift.util.CoinFormat

/** Live trade panel: item name(s) + anchor + offer prices. */
object LowballTradePanelState {
    @Volatile
    var current: Panel? = null

    data class Panel(
        val itemNames: List<String> = emptyList(),
        val firstOffer: String = "—",
        val maxOffer: String = "—",
        val sellPrice: String = "—",
        val anchorPrice: String = "—",
        val anchorDetail: String = "",
        val offerDetail: String = "",
        val pricingState: PricingState = PricingState.IDLE,
    )

    enum class PricingState {
        IDLE,
        LOADING,
        READY,
        FAILED,
    }

    fun clear() {
        current = null
    }

    fun showWaiting() {
        current = Panel()
    }

    fun showItems(itemNames: List<String>) {
        current = Panel(itemNames = itemNames)
    }

    fun setPricingLoading(itemName: String) {
        val prev = current
        current = (prev ?: Panel(itemNames = listOf(itemName))).copy(
            itemNames = prev?.itemNames?.takeIf { it.isNotEmpty() } ?: listOf(itemName),
            pricingState = PricingState.LOADING,
            anchorPrice = "…",
            anchorDetail = "Fetching sold comps…",
        )
    }

    fun setPricingFailed(reason: String) {
        val prev = current ?: return
        current = prev.copy(
            pricingState = PricingState.FAILED,
            anchorPrice = "—",
            anchorDetail = reason.take(80),
        )
    }

    fun applyAnchorResult(result: AnchorPriceService.Result) {
        val prev = current
        val rank = result.anchorPriceRank
        val ord = when (rank) {
            1 -> "1st"
            2 -> "2nd"
            3 -> "3rd"
            else -> "${rank}th"
        }
        val anchorStr = CoinFormat.formatPlain(CoinFormat.roundTradePrice(result.anchorPrice))
        val timeLabel = result.anchorSellTimeLabel()
        val sourceTag = when (result.anchorSource) {
            "active_bin" -> "6-comp BIN"
            "community_lbin" -> "lbin"
            else -> "6-comp sold"
        }
        val names = prev?.itemNames?.takeIf { it.isNotEmpty() } ?: listOf(result.tradeItemName)
        current = (prev ?: Panel()).copy(
            itemNames = names,
            anchorPrice = anchorStr,
            anchorDetail = "cheapest of 6 · $sourceTag · $timeLabel",
            sellPrice = anchorStr,
            pricingState = PricingState.READY,
        )
    }
}
