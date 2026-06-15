package dev.drift.data.pricing

import dev.drift.data.api.BazaarApi

/**
 * Live Bazaar prices for modifiers (refreshed with [BazaarApi.refreshIfStale]).
 * Not persisted to disk — recomputed when ranking attributes per trade item.
 */
object AttributeBazaarValues {
    private const val RECOMBOBULATOR_ID = "RECOMBOBULATOR_3000"
    private const val HOT_POTATO_BOOK_ID = "HOT_POTATO_BOOK"

    data class PricedModifier(
        val productId: String,
        val display: String,
        val instantBuy: Double,
    )

    fun recombValue(): Double? = modifierPrice(RECOMBOBULATOR_ID, "Recombobulator 3000")?.instantBuy

    fun hotPotatoBookValue(): Double? = modifierPrice(HOT_POTATO_BOOK_ID, "Hot Potato Book")?.instantBuy

    /** Snapshot of modifier Bazaar prices used for the last rank pass (debug / negotiator). */
    fun snapshotForPrompt(): List<String> {
        BazaarApi.refreshIfStale()
        val lines = mutableListOf<String>()
        recombValue()?.let { lines += "recombobulator_3000: ${it.toLong()}" }
        hotPotatoBookValue()?.let { lines += "hot_potato_book: ${it.toLong()}" }
        return lines
    }

    private fun modifierPrice(productId: String, display: String): PricedModifier? {
        val buy = BazaarApi.instantBuy(productId) ?: return null
        if (buy <= 0.0) return null
        return PricedModifier(productId = productId, display = display, instantBuy = buy)
    }
}
