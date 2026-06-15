package dev.drift.data.ai

import dev.drift.data.pricing.TradeAutomationDatabase

data class StoredComp(
    val id: Long,
    val internalId: String?,
    val displayName: String,
    val attributesSummary: String,
    val price: Double,
    val capturedAtMs: Long,
    val sourceType: String,
    val vector: FloatArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StoredComp) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

/** In-memory only — SQL vector table removed. */
object ItemVectorStore {
    fun init() {
        TradeAutomationDatabase.init()
    }

    fun index(
        internalId: String?,
        displayName: String,
        attributesSummary: String,
        price: Double,
        vector: FloatArray,
        sourceType: String = "trade",
    ) {
        // no-op
    }

    fun loadRecent(limit: Int = 500, windowDays: Int = 7): List<StoredComp> = emptyList()

    fun count(): Int = 0
}
