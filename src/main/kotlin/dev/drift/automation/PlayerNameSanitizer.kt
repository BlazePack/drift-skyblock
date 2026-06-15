package dev.drift.automation

import dev.drift.data.pricing.ItemAnalyzer

/** Valid Minecraft / Hypixel usernames only — strips ranks, colors, and junk from chat or entities. */
object PlayerNameSanitizer {
    private val USERNAME = Regex("^[A-Za-z0-9_]{3,16}$")
    private val USERNAME_TOKEN = Regex("""\b[A-Za-z0-9_]{3,16}\b""")

    private val visitLine = Regex(
        """\b([A-Za-z0-9_]{3,16})\s+is visiting your island!?\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val leaveLine = Regex(
        """\b([A-Za-z0-9_]{3,16})\s+left your island!?\s*$""",
        RegexOption.IGNORE_CASE,
    )

    fun fromVisitChatLine(plain: String): String? =
        visitLine.find(stripFormatting(plain))?.groupValues?.get(1)?.let { sanitize(it) }

    fun fromLeaveChatLine(plain: String): String? =
        leaveLine.find(stripFormatting(plain))?.groupValues?.get(1)?.let { sanitize(it) }

    /** Returns a valid username or null (never rank tags, color codes, or symbols). */
    fun sanitize(raw: String): String? {
        val stripped = stripFormatting(raw)
        if (stripped.isEmpty()) return null
        if (USERNAME.matches(stripped)) return stripped
        return USERNAME_TOKEN.findAll(stripped)
            .map { it.value }
            .filter { USERNAME.matches(it) }
            .lastOrNull()
    }

    fun stripFormatting(text: String): String {
        var s = text
        s = s.replace('\u00a7', '§')
        s = ItemAnalyzer.stripColor(s)
        s = s.replace(Regex("§."), "")
        s = s.replace(Regex("&[0-9a-fk-or]", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("""\[[^\]]*]"""), "")
        s = s.replace(Regex("""[⌬⏣✦★☆✿❤♥•·]"""), "")
        return s.trim()
    }
}
