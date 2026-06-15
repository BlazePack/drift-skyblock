package dev.drift.data.api

import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import dev.drift.core.ModConstants
import dev.drift.util.HttpFetch
import org.slf4j.LoggerFactory
import java.util.Collections

/** Resolves Cofl `auctioneerId` (profile UUID) → Minecraft IGN. */
object CoflPlayerNames {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-cofl-names")
    private const val COFL_BASE = "https://sky.coflnet.com/api/player"
    private const val MOJANG_PROFILE = "https://sessionserver.mojang.com/session/minecraft/profile"
    private const val CACHE_MAX = 2000

    private val cache = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(CACHE_MAX, 0.75f) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
                size > CACHE_MAX
        },
    )

    @Volatile
    private var rateLimitedUntilMs = 0L

    fun resolve(uuid: String?): String? {
        if (uuid.isNullOrBlank()) return null
        if (System.currentTimeMillis() < rateLimitedUntilMs) return null
        val key = normalizeUuid(uuid)
        cache[key]?.let { return it }
        val name = fetchCoflOne(key) ?: fetchMojangProfile(key) ?: return null
        cache[key] = name
        return name
    }

    fun resolveBatch(uuids: Collection<String>): Map<String, String> {
        val keys = uuids.map { normalizeUuid(it) }.filter { it.isNotBlank() }.distinct()
        if (keys.isEmpty()) return emptyMap()
        val out = mutableMapOf<String, String>()
        val missing = mutableListOf<String>()
        for (key in keys) {
            cache[key]?.let {
                out[key] = it
                continue
            }
            missing += key
        }
        if (missing.isEmpty()) return out
        for (chunk in missing.chunked(50)) {
            val fetched = fetchCoflBatch(chunk)
            for ((id, name) in fetched) {
                cache[id] = name
                out[id] = name
            }
        }
        if (System.currentTimeMillis() >= rateLimitedUntilMs) {
            for (key in missing) {
                if (out.containsKey(key)) continue
                resolve(key)?.let { out[key] = it }
            }
        }
        return out
    }

    private fun fetchCoflOne(uuid: String): String? {
        val response = HttpFetch.getResult("$COFL_BASE/$uuid/name", timeoutSeconds = 15) ?: return null
        if (response.statusCode == 429) {
            noteRateLimited()
            return null
        }
        if (response.statusCode !in 200..299) return null
        return parseCoflNameBody(response.body)
    }

    private fun fetchCoflBatch(uuids: List<String>): Map<String, String> {
        if (uuids.isEmpty()) return emptyMap()
        val json = com.google.gson.Gson().toJson(uuids)
        val response = HttpFetch.postResult(
            "$COFL_BASE/names",
            json,
            mapOf("Content-Type" to "application/json"),
            timeoutSeconds = 20,
        ) ?: return emptyMap()
        if (response.statusCode == 429) {
            noteRateLimited()
            return emptyMap()
        }
        if (response.statusCode !in 200..299) return emptyMap()
        val body = response.body
        return try {
            val type = object : TypeToken<Map<String, String>>() {}.type
            val map: Map<String, String> = com.google.gson.Gson().fromJson(body, type)
            map.mapNotNull { (id, name) ->
                val key = normalizeUuid(id)
                val clean = parseCoflNameBody(name) ?: return@mapNotNull null
                key to clean
            }.toMap()
        } catch (e: Exception) {
            log.warn("Failed to parse batch player names", e)
            emptyMap()
        }
    }

    private fun fetchMojangProfile(uuidNoDashes: String): String? {
        val dashed = toDashedUuid(uuidNoDashes) ?: return null
        val body = HttpFetch.get("$MOJANG_PROFILE/$dashed", timeoutSeconds = 12) ?: return null
        return try {
            val root = JsonParser.parseString(body).asJsonObject
            root.get("name")?.asString?.trim()?.takeIf { it.isNotBlank() && !looksLikeUuid(it) }
        } catch (e: Exception) {
            log.debug("Mojang profile lookup failed for {}", uuidNoDashes, e)
            null
        }
    }

    private fun parseCoflNameBody(body: String): String? {
        val trimmed = body.trim()
        if (trimmed.startsWith("{")) {
            return try {
                val obj = JsonParser.parseString(trimmed).asJsonObject
                obj.get("name")?.asString?.trim()?.takeIf { it.isNotBlank() && !looksLikeUuid(it) }
            } catch (_: Exception) {
                null
            }
        }
        val plain = trimmed.removeSurrounding("\"")
        return plain.takeIf { it.isNotBlank() && !looksLikeUuid(plain) }
    }

    private fun normalizeUuid(raw: String): String = raw.trim().lowercase().replace("-", "")

    private fun toDashedUuid(noDashes: String): String? {
        val s = noDashes.replace("-", "")
        if (s.length != 32) return null
        return "${s.substring(0, 8)}-${s.substring(8, 12)}-${s.substring(12, 16)}-" +
            "${s.substring(16, 20)}-${s.substring(20, 32)}"
    }

    private fun looksLikeUuid(s: String): Boolean =
        s.length in 32..36 && s.replace("-", "").all { it.isDigit() || it in 'a'..'f' }

    private fun noteRateLimited(cooldownMs: Long = 60_000) {
        rateLimitedUntilMs = System.currentTimeMillis() + cooldownMs
        log.warn("Cofl player-name API rate limited — skipping lookups for {}s", cooldownMs / 1000)
    }
}
