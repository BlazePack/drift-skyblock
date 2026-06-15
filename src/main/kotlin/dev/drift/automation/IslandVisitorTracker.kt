package dev.drift.automation

/**
 * Guests on your private island — chat visit/leave + world scan (valid usernames only).
 */
object IslandVisitorTracker {
    private val seen = linkedSetOf<String>()

    fun reset() {
        seen.clear()
    }

    fun onIslandVisit(playerName: String) {
        val name = PlayerNameSanitizer.sanitize(playerName) ?: return
        seen.add(name)
    }

    fun removeVisitor(playerName: String) {
        val name = PlayerNameSanitizer.sanitize(playerName) ?: playerName.trim()
        seen.removeIf { it.equals(name, ignoreCase = true) }
    }

    /** Replace list with a fresh scan (hub → island, island → hub, periodic island refresh). */
    fun replaceVisitors(playerNames: Collection<String>) {
        seen.clear()
        for (raw in playerNames) {
            PlayerNameSanitizer.sanitize(raw)?.let { seen.add(it) }
        }
    }

    fun visitorCount(): Int = seen.size

    fun allVisitors(): List<String> = seen.toList()

    fun hasVisitor(playerName: String): Boolean =
        seen.any { it.equals(playerName, ignoreCase = true) }
}
