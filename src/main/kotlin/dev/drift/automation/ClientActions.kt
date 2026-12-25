package dev.drift.automation

import dev.drift.core.ModConstants
import dev.drift.features.trading.TradeSessionFeature
import net.minecraft.client.Minecraft
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentLinkedQueue

/** Sends chat/commands from the local player (Hypixel must allow the action). */
object ClientActions {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-actions")

    @Volatile
    private var shutDown = false

    /** For a live update: this copy of Drift must not send anything any more, even from late callbacks. */
    fun shutDown() {
        shutDown = true
        pendingChat.clear()
    }

    private data class PendingLine(val message: String, val expiresAtMs: Long)

    private val pendingChat = ConcurrentLinkedQueue<PendingLine>()
    private const val PENDING_CHAT_TTL_MS = 20_000L

    /**
     * Conversational chat. Deferred while the Hypixel trade menu is open — the trade
     * GUI's coin entry reads typed chat, so a line sent mid-trade would be swallowed
     * as a coin amount. Deferred lines flush (one per tick) once the menu closes.
     */
    fun sendChat(message: String) {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return
        if (isTradeMenuOpen()) {
            log.info("Chat deferred (trade menu open) → {}", trimmed)
            pendingChat += PendingLine(trimmed, System.currentTimeMillis() + PENDING_CHAT_TTL_MS)
            return
        }
        sendChatNow(trimmed)
    }

    /** Immediate send — ONLY for trade-menu coin entry, which must go out while it's open. */
    fun sendChatNow(message: String) {
        if (shutDown) return
        val player = Minecraft.getInstance().player ?: return
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return
        if (!trimmed.startsWith("/")) lastAttemptedChat = trimmed
        log.info("Chat → {}", trimmed)
        player.connection.sendChat(trimmed)
    }

    @Volatile
    private var lastAttemptedChat: String? = null

    @Volatile
    private var lastDuplicateRetryMs = 0L

    /**
     * Hypixel said "You cannot say the same message twice!" — the last chat line we
     * sent was swallowed. Resync the variator to it and resend a varied version.
     */
    fun onDuplicateMessageBlocked() {
        val attempted = lastAttemptedChat ?: return
        val now = System.currentTimeMillis()
        // One retry per block; if the variant somehow gets blocked too, don't loop.
        if (now - lastDuplicateRetryMs < 3_000L) return
        lastDuplicateRetryMs = now
        val variant = ChatLineVariator.variantAfterBlock(attempted)
        log.info("Duplicate blocked — resending as variant → {}", variant)
        pendingChat += PendingLine(variant, now + PENDING_CHAT_TTL_MS)
    }

    /** Called every client tick to flush chat deferred while a trade menu was open. */
    fun tick() {
        if (pendingChat.isEmpty()) return
        val now = System.currentTimeMillis()
        while (true) {
            val head = pendingChat.peek() ?: return
            if (head.expiresAtMs >= now) break
            pendingChat.poll()
            log.info("Dropped stale deferred chat → {}", head.message)
        }
        if (isTradeMenuOpen()) return
        pendingChat.poll()?.let { sendChatNow(it.message) }
    }

    private fun isTradeMenuOpen(): Boolean =
        runCatching { TradeSessionFeature.isInTrade() }.getOrDefault(false)

    fun runCommand(command: String) {
        if (shutDown) return
        val player = Minecraft.getInstance().player ?: return
        val cmd = command.trim().removePrefix("/")
        if (cmd.isEmpty()) return
        log.info("Command → /{}", cmd)
        player.connection.sendCommand(cmd)
    }

    fun sendTradeRequest(playerName: String) {
        runCommand("trade $playerName")
    }
}
