package dev.drift.automation

/**
 * Hypixel blocks "You cannot say the same message twice!" when a line equals your
 * previously SENT message. This tracks the last line actually sent and rotates
 * suffixes so any repeat is always textually different from the previous send.
 */
object ChatLineVariator {
    private val suffixes = listOf(" fr", " ngl", " tbh", " rn", " btw")

    @Volatile
    private var lastSentLine: String = ""

    @Volatile
    private var suffixIdx = -1

    @Synchronized
    fun reset() {
        lastSentLine = ""
        suffixIdx = -1
    }

    /**
     * Called after Hypixel actually blocked [attempted] ("You cannot say the same
     * message twice!") — our last-sent tracking was out of sync (manual typing,
     * reconnect, another sender). Resync to the blocked text and return a variant
     * guaranteed to differ from it.
     */
    @Synchronized
    fun variantAfterBlock(attempted: String): String {
        val trimmed = attempted.trim()
        // The server's "last message" is effectively this text — resync to it.
        lastSentLine = trimmed
        val base = stripKnownSuffix(trimmed)
        repeat(suffixes.size) {
            suffixIdx = (suffixIdx + 1) % suffixes.size
            val candidate = base + suffixes[suffixIdx]
            if (!candidate.equals(trimmed, ignoreCase = true)) {
                lastSentLine = candidate
                return candidate
            }
        }
        val fallback = "$base.."
        lastSentLine = fallback
        return fallback
    }

    private fun stripKnownSuffix(line: String): String {
        for (s in suffixes) {
            if (line.endsWith(s, ignoreCase = true)) return line.dropLast(s.length).trimEnd()
        }
        return line
    }

    /** Returns [raw] or a varied version guaranteed to differ from the last sent line. */
    @Synchronized
    fun nextSendable(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return trimmed
        if (!trimmed.equals(lastSentLine, ignoreCase = true)) {
            lastSentLine = trimmed
            return trimmed
        }
        // Identical to the previous send — rotate to a suffix that differs from it.
        repeat(suffixes.size) {
            suffixIdx = (suffixIdx + 1) % suffixes.size
            val candidate = trimmed + suffixes[suffixIdx]
            if (!candidate.equals(lastSentLine, ignoreCase = true)) {
                lastSentLine = candidate
                return candidate
            }
        }
        val fallback = "$trimmed."
        lastSentLine = fallback
        return fallback
    }
}
