package dev.drift.automation

import dev.drift.core.ModConstants
import org.slf4j.LoggerFactory
import java.util.ArrayDeque
import kotlin.random.Random

/**
 * Hub advert timing: first send 3s after entering a hub, then every 8–12s.
 * Stops walking 2s before chat, sends, then resumes [HubWaypointPath].
 */
object LowballAdvertScheduler {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-lowball-advert")

    enum class TickResult {
        IDLE,
        WAITING,
        SENT,
        NEED_HUB_SWITCH,
    }

    private const val FIRST_DELAY_MS = 3_000L
    private const val MIN_INTERVAL_MS = 8_000L
    private const val MAX_INTERVAL_MS = 12_000L
    private const val PRE_SEND_PAUSE_MS = 2_000L
    private const val RECENT_SENT_MAX = 24

    private enum class SendPhase {
        WAITING,
        PAUSED_BEFORE_SEND,
    }

    private var active = false
    private var nextSendAtMs = 0L
    private var sendPhase = SendPhase.WAITING
    private var templateIndex = 0
    private var suffixCounter = 0

    private val recentSent = ArrayDeque<String>(RECENT_SENT_MAX)

    @Volatile
    private var lastAdvertSentAtMs = 0L

    fun startPatrol() {
        active = true
        nextSendAtMs = System.currentTimeMillis() + FIRST_DELAY_MS
        sendPhase = SendPhase.WAITING
        templateIndex = 0
        suffixCounter = 0
        recentSent.clear()
        lastAdvertSentAtMs = 0L
        HubWaypointPath.setMovementPaused(false)
        log.info("Advert scheduler started (first send in {}s)", FIRST_DELAY_MS / 1000)
    }

    fun reset() {
        active = false
        sendPhase = SendPhase.WAITING
        recentSent.clear()
        HubWaypointPath.setMovementPaused(false)
    }

    fun isActive(): Boolean = active

    fun isPausedForSend(): Boolean = sendPhase == SendPhase.PAUSED_BEFORE_SEND

    fun wasRecentAdvertSend(withinMs: Long = 20_000L): Boolean {
        val sent = lastAdvertSentAtMs
        return sent > 0L && System.currentTimeMillis() - sent <= withinMs
    }

    fun onDuplicateRejected() {
        if (!wasRecentAdvertSend()) return
        if (recentSent.isNotEmpty()) {
            recentSent.removeLast()
        }
        log.warn("Hub advert rejected as duplicate — will pick a different line next send")
    }

    fun tick(): TickResult {
        if (!active) return TickResult.IDLE
        val now = System.currentTimeMillis()

        when (sendPhase) {
            SendPhase.WAITING -> {
                if (now >= nextSendAtMs - PRE_SEND_PAUSE_MS) {
                    HubWaypointPath.setMovementPaused(true)
                    sendPhase = SendPhase.PAUSED_BEFORE_SEND
                }
                if (now < nextSendAtMs) return TickResult.WAITING
                return afterSend(now)
            }
            SendPhase.PAUSED_BEFORE_SEND -> {
                HubWaypointPath.setMovementPaused(true)
                if (now < nextSendAtMs) return TickResult.WAITING
                return afterSend(now)
            }
        }
    }

    private fun afterSend(now: Long): TickResult {
        if (!sendAdvert(now)) {
            resumeWalking(now)
            return TickResult.WAITING
        }
        resumeWalking(now)
        return if (HubAdvertPatrol.onAdvertSent()) {
            active = false
            TickResult.NEED_HUB_SWITCH
        } else {
            TickResult.SENT
        }
    }

    private fun sendAdvert(now: Long): Boolean {
        val purse = HubPurseReader.readPurse()
        if (purse == null) {
            log.warn("Skipping hub advert — purse not found on scoreboard")
            return false
        }

        val templates = LowballAdvertMessages.parseTemplates(LowballAdvertMessages.rawMessage())
        if (templates.isEmpty()) {
            log.warn("Skipping hub advert — set message with /drift lowball msg")
            return false
        }

        val line = pickUniqueLine(templates, purse)
        ClientActions.sendChat(line)
        lastAdvertSentAtMs = System.currentTimeMillis()
        log.info("Hub advert: {}", line)
        return true
    }

    private fun resumeWalking(now: Long) {
        HubWaypointPath.setMovementPaused(false)
        sendPhase = SendPhase.WAITING
        scheduleNext(now)
    }

    private fun pickUniqueLine(templates: List<String>, purse: Double): String {
        repeat(templates.size + 1) {
            val line = buildSingleTemplate(templates, purse, templateIndex)
            if (!isRecentlySent(line)) {
                rememberSent(line)
                templateIndex = (templateIndex + 1) % templates.size
                return line
            }
            templateIndex = (templateIndex + 1) % templates.size
        }

        val base = buildSingleTemplate(templates, purse, templateIndex)
        val variant = appendUniqueSuffix(base)
        rememberSent(variant)
        templateIndex = (templateIndex + 1) % templates.size
        log.debug("Hub advert using unique suffix variant")
        return variant
    }

    private fun buildSingleTemplate(templates: List<String>, purse: Double, index: Int): String {
        val template = templates[index % templates.size]
        return LowballAdvertMessages.buildLine(listOf(template), purse)
    }

    private fun isRecentlySent(line: String): Boolean = line in recentSent

    private fun rememberSent(line: String) {
        recentSent.addLast(line)
        while (recentSent.size > RECENT_SENT_MAX) {
            recentSent.removeFirst()
        }
    }

    private fun appendUniqueSuffix(line: String): String {
        suffixCounter = (suffixCounter + 1) % 4
        return line + "\u200B".repeat(suffixCounter + 1)
    }

    private fun scheduleNext(now: Long) {
        nextSendAtMs = now + Random.nextLong(MIN_INTERVAL_MS, MAX_INTERVAL_MS + 1)
    }
}
