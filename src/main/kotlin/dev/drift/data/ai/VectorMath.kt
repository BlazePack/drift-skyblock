package dev.drift.data.ai

import kotlin.math.sqrt

object VectorMath {
    fun normalize(vector: FloatArray): FloatArray {
        var sum = 0.0
        for (v in vector) sum += v * v
        val norm = sqrt(sum).toFloat()
        if (norm <= 1e-8f) return vector
        return FloatArray(vector.size) { i -> vector[i] / norm }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Double {
        if (a.size != b.size) return 0.0
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na) * sqrt(nb)
        return if (denom <= 1e-12) 0.0 else dot / denom
    }

    fun toStorageString(vector: FloatArray): String =
        vector.joinToString(",") { "%.6f".format(it) }

    fun fromStorageString(raw: String, dimensions: Int): FloatArray? {
        val parts = raw.split(',')
        if (parts.size != dimensions) return null
        return try {
            FloatArray(dimensions) { i -> parts[i].toFloat() }
        } catch (_: Exception) {
            null
        }
    }
}
