package dev.drift.automation

import dev.drift.config.ConfigManager

/** Trade GUI open duration and chat delays for `/drift lowball start`. */
object LowballTradeTiming {
    fun tradeOpenMs(itemCount: Int): Long {
        val cfg = ConfigManager.config.islandLowball
        val count = itemCount.coerceAtLeast(1)
        val tier = if (count >= 4) 4 else count
        val seconds = cfg.tradeOpenSecondsByItemCount[tier]
            ?: cfg.tradeOpenSecondsByItemCount[4]
            ?: 9
        return seconds.coerceIn(1, 120) * 1000L
    }

    fun postCloseChatDelayMs(): Long =
        ConfigManager.config.islandLowball.postCloseChatDelayMs.coerceIn(0L, 120_000L)

    fun chatPingDelayMs(): Long =
        ConfigManager.config.islandLowball.chatPingDelayMs.coerceIn(3_000L, 300_000L)

    fun pricingHoldDelayMs(): Long =
        ConfigManager.config.islandLowball.pricingHoldDelayMs.coerceIn(0L, 120_000L)

    fun pricingHoldRepeatMs(): Long =
        ConfigManager.config.islandLowball.pricingHoldRepeatMs.coerceIn(5_000L, 300_000L)

    fun parseTimeSpec(raw: String): Map<Int, Int>? {
        val map = mutableMapOf<Int, Int>()
        for (part in raw.split(';')) {
            val segment = part.trim()
            if (segment.isEmpty()) continue
            val m = Regex("""(\d+)\+?\s*-\s*(\d+)""").find(segment) ?: continue
            val key = m.groupValues[1].toIntOrNull() ?: continue
            val sec = m.groupValues[2].toIntOrNull()?.coerceIn(1, 120) ?: continue
            map[key] = sec
        }
        return map.takeIf { it.isNotEmpty() }
    }

    fun formatTimeTable(): String {
        val m = ConfigManager.config.islandLowball.tradeOpenSecondsByItemCount
        val keys = m.keys.sorted()
        return keys.joinToString(" · ") { k ->
            val label = if (k >= 4) "4+" else k.toString()
            "$label→${m[k]}s"
        }
    }
}
