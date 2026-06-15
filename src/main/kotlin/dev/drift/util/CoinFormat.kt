package dev.drift.util

import kotlin.math.abs
import kotlin.math.roundToLong

object CoinFormat {
    private const val TEN_MILLION = 10_000_000.0
    private const val ROUND_100K = 100_000.0
    private const val ROUND_1M = 1_000_000.0

    /** Under 10M → nearest 100k; 10M and above → nearest 1M. */
    fun roundTradePrice(value: Double): Double {
        if (!value.isFinite() || value <= 0.0) return 0.0
        val step = if (value < TEN_MILLION) ROUND_100K else ROUND_1M
        return (value / step).roundToLong() * step
    }
    fun format(value: Double, color: Boolean = true): String {
        val prefix = when {
            !color -> ""
            value < 0 -> "§c"
            else -> "§6"
        }
        return prefix + formatPlain(abs(value))
    }

    /** Compact amount for Hypixel trade / AH price entry (e.g. 2m, 79m, 1.5b). */
    fun formatTradeEntry(value: Double): String {
        val v = abs(value)
        return when {
            v >= 1_000_000_000 -> {
                val b = v / 1_000_000_000.0
                if (b == b.toLong().toDouble()) "${b.toLong()}b" else String.format("%.1fb", b)
            }
            v >= 1_000_000 -> {
                val m = v / 1_000_000.0
                if (m == m.toLong().toDouble()) "${m.toLong()}m" else String.format("%.1fm", m)
            }
            v >= 1_000 -> {
                val k = v / 1_000.0
                if (k == k.toLong().toDouble()) "${k.toLong()}k" else String.format("%.1fk", k)
            }
            else -> String.format("%.0f", v)
        }
    }

    fun formatPlain(value: Double): String {
        val v = abs(value)
        return when {
            v >= 1_000_000_000 -> String.format("%.2fB", v / 1_000_000_000.0)
            v >= 1_000_000 -> String.format("%.2fM", v / 1_000_000.0)
            v >= 10_000 -> String.format("%.1fk", v / 1_000.0)
            v >= 1_000 -> String.format("%.2fk", v / 1_000.0)
            else -> String.format("%.0f", v)
        }
    }

    fun parse(input: String): Double? {
        val cleaned = input.trim().lowercase().replace(",", "").replace("_", "")
        if (cleaned.isEmpty()) return null
        val multiplier = when {
            cleaned.endsWith("b") -> 1_000_000_000.0
            cleaned.endsWith("m") -> 1_000_000.0
            cleaned.endsWith("k") -> 1_000.0
            else -> 1.0
        }
        val numeric = cleaned.trimEnd('b', 'm', 'k')
        return numeric.toDoubleOrNull()?.times(multiplier)
    }
}
