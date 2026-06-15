package dev.drift.automation

import dev.drift.config.ConfigManager
import dev.drift.core.ModConstants
import dev.drift.data.pricing.LowballExcludeList
import dev.drift.hypixel.SkyBlockLocationDetector
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import org.slf4j.LoggerFactory
import java.util.ArrayDeque
import java.util.regex.Pattern

/**
 * Agent 1 chat feed: every game chat line is logged (terminal), parsed, and routed.
 * Trade requests → `/trade {player}`; island visits → visitor count.
 */
object IslandChatMonitor {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-chat")

    private const val MAX_RECENT_LINES = 256
    private const val MAX_ISLAND_LINES = 128

    private val recentLines = ArrayDeque<String>(MAX_RECENT_LINES)
    private val islandRecentLines = ArrayDeque<String>(MAX_ISLAND_LINES)

    private val tradeWants = Pattern.compile(
        """([A-Za-z0-9_]{3,16})\s+wants to trade(?:\s+with\s+you)?""",
        Pattern.CASE_INSENSITIVE,
    )
    private val tradeSentHas = Pattern.compile(
        """([A-Za-z0-9_]{3,16})\s+has sent you a trade request""",
        Pattern.CASE_INSENSITIVE,
    )
    private val tradeSent = Pattern.compile(
        """([A-Za-z0-9_]{3,16})\s+sent you a trade request""",
        Pattern.CASE_INSENSITIVE,
    )
    private val tradeRequestFrom = Pattern.compile(
        """trade request.*?([A-Za-z0-9_]{3,16})""",
        Pattern.CASE_INSENSITIVE,
    )
    private val tradeCompleted = Pattern.compile(
        """trade completed with\s+([A-Za-z0-9_]{3,16})""",
        Pattern.CASE_INSENSITIVE,
    )
    private val publicChatLine = Pattern.compile(
        """^(?:\[[^\]]+\]\s*)*([A-Za-z0-9_]{3,16})\s*:\s*(.+)$""",
    )

    @Volatile
    var lastSpeaker: String? = null
        private set

    @Volatile
    var lastMessagePlain: String = ""
        private set

    /** Player who most recently sent a trade request (consumed when we run /trade). */
    @Volatile
    private var pendingTradeFrom: String? = null

    fun onGameMessage(message: Component) {
        val plain = PlayerNameSanitizer.stripFormatting(ChatComponentUtil.plainText(message)).trim()
        if (plain.isEmpty()) return

        lastMessagePlain = plain
        appendRecent(plain)
        if (LowballStartLoop.isRunning() && SkyBlockLocationDetector.isOnPrivateIsland()) {
            appendIslandRecent(plain)
        }
        log.info("[CHAT] {}", plain)

        if (plain.contains("cannot say the same message twice", ignoreCase = true)) {
            LowballAdvertScheduler.onDuplicateRejected()
            if (!LowballAdvertScheduler.wasRecentAdvertSend(withinMs = 5_000L)) {
                ClientActions.onDuplicateMessageBlocked()
            }
        }
        if (plain.contains("SERVER_FULL", ignoreCase = true) &&
            plain.contains("Couldn't warp", ignoreCase = true)
        ) {
            LowballStartLoop.onHubServerFull()
        }

        parseIslandVisit(plain)
        parseIslandLeave(plain)
        parseTradeRequest(plain)
        parseTradeCompleted(plain)
        routePlayerSpeech(plain)
    }

    fun recentChatLines(limit: Int = 32): List<String> {
        synchronized(recentLines) {
            val all = recentLines.toList()
            return all.takeLast(limit.coerceAtMost(all.size))
        }
    }

    /** Chat since last island warp — excludes hub lines for negotiator / trade nudge. */
    fun recentIslandChatLines(limit: Int = 24): List<String> {
        synchronized(islandRecentLines) {
            val all = islandRecentLines.toList()
            return all.takeLast(limit.coerceAtMost(all.size))
        }
    }

    fun clearIslandChatBuffer() {
        synchronized(islandRecentLines) {
            islandRecentLines.clear()
        }
    }

    fun peekPendingTradeFrom(): String? = pendingTradeFrom

    fun consumePendingTradeFrom(): String? {
        val p = pendingTradeFrom
        pendingTradeFrom = null
        return p
    }

    fun clearPendingTradeFrom() {
        pendingTradeFrom = null
    }

    fun takeTradeRequestFor(playerName: String): Boolean {
        val pending = pendingTradeFrom ?: return false
        if (!pending.equals(playerName, ignoreCase = true)) return false
        pendingTradeFrom = null
        return true
    }

    fun clearPendingTrade() {
        pendingTradeFrom = null
    }

    private fun appendRecent(line: String) {
        synchronized(recentLines) {
            while (recentLines.size >= MAX_RECENT_LINES) {
                recentLines.removeFirst()
            }
            recentLines.addLast(line)
        }
    }

    private fun appendIslandRecent(line: String) {
        if (line.startsWith("Drift ", ignoreCase = true)) return
        synchronized(islandRecentLines) {
            while (islandRecentLines.size >= MAX_ISLAND_LINES) {
                islandRecentLines.removeFirst()
            }
            islandRecentLines.addLast(line)
        }
    }

    private fun parseIslandVisit(plain: String) {
        val cleaned = PlayerNameSanitizer.stripFormatting(plain)
        val name = PlayerNameSanitizer.fromVisitChatLine(cleaned) ?: return
        if (!isSelf(name)) {
            IslandVisitorTracker.onIslandVisit(name)
            LowballStartLoop.onVisitorJoinedIsland(name)
        }
    }

    private fun parseIslandLeave(plain: String) {
        val name = PlayerNameSanitizer.fromLeaveChatLine(PlayerNameSanitizer.stripFormatting(plain)) ?: return
        if (isSelf(name)) return
        IslandVisitorTracker.removeVisitor(name)
        if (LowballStartLoop.isRunning()) {
            IslandTradeSessionManager.onVisitorLeftIsland(name)
        }
    }

    private fun parseTradeRequest(plain: String) {
        if (plain.startsWith("You have sent a trade request", ignoreCase = true) ||
            plain.contains("sent a trade request to", ignoreCase = true) ||
            plain.contains("already have an outgoing", ignoreCase = true)
        ) {
            return
        }
        val rawPlayer = firstGroup(tradeSentHas, plain)
            ?: firstGroup(tradeWants, plain)
            ?: firstGroup(tradeSent, plain)
            ?: firstGroup(tradeRequestFrom, plain)
            ?: return
        val player = PlayerNameSanitizer.sanitize(rawPlayer) ?: return
        if (isSelf(player)) return
        lastSpeaker = player
        pendingTradeFrom = player
        if (LowballStartLoop.isRunning()) {
            IslandTradeRequestNudge.onTradeRequestFrom(player)
        }
        log.info("Trade request from {}", player)
        val lowballAccept = LowballStartLoop.isRunning() &&
            LowballIslandTradeHandler.shouldAutoAcceptTradeFrom(player)
        if (lowballAccept) {
            runOnClient {
                ClientActions.sendTradeRequest(player)
                log.info("Sent /trade {}", player)
            }
        }
    }

    private fun parseTradeCompleted(plain: String) {
        tradeCompleted.matcher(plain.lowercase()).let { m ->
            if (m.find()) {
                val player = m.group(1)
                if (LowballStartLoop.isRunning()) {
                    IslandTradeSessionManager.onTradeCompleted(player)
                }
            }
        }
    }

    private fun routePlayerSpeech(plain: String) {
        val parsed = parsePlayerMessage(plain) ?: extractVisitorSpeechFromContext(plain)
        if (parsed == null) return
        val (speaker, body) = parsed
        if (isSelf(speaker) || body.isBlank()) return
        lastSpeaker = speaker
        if (LowballStartLoop.isRunning() && SkyBlockLocationDetector.isOnPrivateIsland() && isShowCommand(body)) {
            redirectShowToTrade(speaker)
            return
        }
        if (LowballStartLoop.isRunning() && SkyBlockLocationDetector.isOnPrivateIsland()) {
            if (LowballExcludeList.matchesText(body)) {
                IslandTradeSessionManager.onExcludedVisitorChat(speaker)
                return
            }
            if (IslandTradeSessionManager.isWaitingPlayer(speaker)) {
                IslandTradeSessionManager.handleInterruptChat(speaker, body)
                return
            }
            if (IslandTradeSessionManager.isActiveVisitor(speaker)) {
                IslandTradeSessionManager.onVisitorChat(speaker, body)
            }
        }
    }

    /** Public island chat lines from a player. */
    fun parsePlayerMessage(plain: String): Pair<String, String>? {
        publicChatLine.matcher(plain.trim()).let { m ->
            if (m.matches()) {
                val speaker = PlayerNameSanitizer.sanitize(m.group(1)) ?: return@let
                return speaker to m.group(2).trim()
            }
        }
        return parseTrailingSpeakerLine(plain)
    }

    private fun parseTrailingSpeakerLine(plain: String): Pair<String, String>? {
        if (plain.startsWith("Drift ", ignoreCase = true)) return null
        if (plain.contains("Drift anchor", ignoreCase = true)) return null
        if (plain.contains("Drift saved", ignoreCase = true)) return null
        if (plain.contains("Drift bundle", ignoreCase = true)) return null
        val idx = plain.lastIndexOf(':')
        if (idx <= 0 || idx >= plain.length - 1) return null
        val body = plain.substring(idx + 1).trim()
        if (body.isEmpty() || body.length > 256) return null
        val before = plain.substring(0, idx).trim()
        val speaker = Regex("""([A-Za-z0-9_]{3,16})\s*$""").find(before)?.groupValues?.get(1)
            ?: return null
        val sanitized = PlayerNameSanitizer.sanitize(speaker) ?: return null
        if (isSelf(sanitized)) return null
        val activeVisitor = IslandTradeSessionManager.activePlayerName()
        if (LowballStartLoop.isRunning() && SkyBlockLocationDetector.isOnPrivateIsland()) {
            if (activeVisitor != null && !sanitized.equals(activeVisitor, ignoreCase = true)) {
                return null
            }
        }
        return sanitized to body
    }

    private fun extractVisitorSpeechFromContext(plain: String): Pair<String, String>? {
        val visitor = IslandTradeSessionManager.activePlayerName() ?: return null
        if (!LowballStartLoop.isRunning()) return null
        if (!IslandTradeSessionManager.isActiveVisitor(visitor)) {
            return null
        }
        if (plain.contains("is visiting your island", ignoreCase = true)) return null
        if (plain.contains("wants to trade", ignoreCase = true)) return null
        if (plain.contains("trade request", ignoreCase = true)) return null

        val parsed = parsePlayerMessage(plain)
        if (parsed != null) return parsed

        val idx = plain.indexOf(visitor, ignoreCase = true)
        if (idx < 0) return null
        val after = plain.substring(idx + visitor.length).trimStart()
        val body = after.removePrefix(":").removePrefix(">").trim()
        if (body.isNotEmpty() && body.length <= 256) return visitor to body
        return null
    }

    private fun firstGroup(pattern: Pattern, plain: String): String? {
        val m = pattern.matcher(plain)
        return if (m.find()) m.group(1) else null
    }

    private fun isSelf(name: String): Boolean {
        val self = Minecraft.getInstance().user?.name ?: return false
        return name.equals(self, ignoreCase = true)
    }

    private fun isShowCommand(body: String): Boolean {
        val trimmed = body.trim().lowercase()
        return trimmed == "/show" || trimmed.startsWith("/show ") || trimmed == "show"
    }

    private fun redirectShowToTrade(visitorName: String) {
        runOnClient {
            val line = TradeRequestNudgeLines.build(visitorName)
            if (line.isNotBlank()) {
                ClientActions.sendChat(PlayerFacingChat.publicLine(line))
                log.info("Redirected /show from {} — asked for trade", visitorName)
            }
        }
    }

    private fun runOnClient(block: () -> Unit) {
        Minecraft.getInstance().execute(block)
    }
}
