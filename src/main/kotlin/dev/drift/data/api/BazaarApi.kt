package dev.drift.data.api

import com.google.gson.annotations.SerializedName
import dev.drift.util.HttpFetch

/**
 * Hypixel public Bazaar endpoint — no API key required.
 * Hypixel bazaar product prices API.
 */
object BazaarApi {
    private const val URL = "https://api.hypixel.net/v2/skyblock/bazaar"

    @Volatile
    private var products: Map<String, BazaarProduct> = emptyMap()

    @Volatile
    private var lastFetchMs: Long = 0L

    private const val REFRESH_MS = 120_000L

    data class BazaarProduct(
        @SerializedName("product_id") val productId: String,
        @SerializedName("quick_status") val quickStatus: QuickStatus,
    )

    data class QuickStatus(
        @SerializedName("buyPrice") val buyPrice: Double,
        @SerializedName("sellPrice") val sellPrice: Double,
        @SerializedName("buyVolume") val buyVolume: Double = 0.0,
        @SerializedName("sellVolume") val sellVolume: Double = 0.0,
    )

    private data class Response(
        val success: Boolean,
        val products: Map<String, BazaarProduct>?,
    )

    fun refreshIfStale(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastFetchMs < REFRESH_MS) return
        val json = HttpFetch.get(URL) ?: return
        val parsed = com.google.gson.Gson().fromJson(json, Response::class.java)
        if (parsed.success && parsed.products != null) {
            products = parsed.products
            lastFetchMs = now
        }
    }

    fun instantBuy(productId: String): Double? = products[productId.uppercase()]?.quickStatus?.buyPrice

    fun instantSell(productId: String): Double? = products[productId.uppercase()]?.quickStatus?.sellPrice

    fun quickStatus(productId: String): QuickStatus? = products[productId.uppercase()]?.quickStatus

    fun isLoaded(): Boolean = products.isNotEmpty()

    fun productCount(): Int = products.size
}
