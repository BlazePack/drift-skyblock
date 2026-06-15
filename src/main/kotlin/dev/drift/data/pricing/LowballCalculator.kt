package dev.drift.data.pricing

object LowballCalculator {
    fun roundPurseTo100m(coins: Double): Double {
        val step = 100_000_000.0
        if (coins <= 0.0) return step
        return kotlin.math.ceil(coins / step) * step
    }
}
