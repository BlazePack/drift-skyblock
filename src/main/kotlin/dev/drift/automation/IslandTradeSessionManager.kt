package dev.drift.automation

import dev.drift.config.ConfigManager
import dev.drift.data.ai.NegotiationPlaybook
import dev.drift.data.ai.NegotiatorAiClient
import dev.drift.data.pricing.BundleOfferCalculator
import dev.drift.data.pricing.BundleOfferResult
import dev.drift.data.pricing.LowballExcludeList
import dev.drift.data.pricing.OfferValueBounds
import dev.drift.data.pricing.TradeItemAttributes
import dev.drift.data.pricing.PricingBlockReason
import dev.drift.data.pricing.PricingConfidence
import dev.drift.data.pricing.PriceEstimate
import dev.drift.data.pricing.PriceSource
import dev.drift.data.pricing.IslandSessionLogDatabase
import dev.drift.data.pricing.MarketEvidence
import dev.drift.data.pricing.SessionPricedItem
import dev.drift.hypixel.SkyBlockLocationDetector
import dev.drift.util.CoinFormat
import net.minecraft.world.item.ItemStack
import java.util.ArrayDeque
import java.util.LinkedHashMap
import java.util.UUID

enum class IslandSessionPhase {
    INTAKE,
    PRICING,
    QUEUED,
    POST_CLOSE_WAIT,
    NEGOTIATING,
    AGREED,
    COMPLETING,
    DONE,
    DECLINED,
}

data class IslandTradeSession(
    val sessionId: String,
    val playerName: String,
    var phase: IslandSessionPhase,
    val items: MutableList<SessionPricedItem> = mutableListOf(),
    /** Fingerprints already logged or pricing in-flight — survives anchor failure. */
    val intakeFingerprints: MutableSet<String> = mutableSetOf(),
    val notifiedSaveFingerprints: MutableSet<String> = mutableSetOf(),
    val pendingVisitorMessages: MutableList<String> = mutableListOf(),
    var bundle: BundleOfferResult? = null,
    var agreedPrice: Double? = null,
    var visitorHasCountered: Boolean = false,
    var openingSent: Boolean = false,
    var pingSent: Boolean = false,
    var pricingPending: Int = 0,
    var pricingFailures: Int = 0,
    var postCloseNegotiateAtMs: Long = 0L,
    var negotiateStartedAtMs: Long = 0L,
    val negotiatorHistory: MutableList<NegotiatorAiClient.ChatMessage> = mutableListOf(),
    var lastNegotiatorLine: String? = null,
    var currentOurOffer: Double? = null,
    var negotiatorRound: Int = 0,
    var lastVisitorAsk: Double? = null,
    var visitorFirmCount: Int = 0,
    /** Times visitor asked "you offer first" during OFFER opening mode. */
    var offerFirstAskCount: Int = 0,
    var openingWasPriceLine: Boolean = false,
    var awaitingVisitorCounter: Boolean = false,
    var idleKickAtMs: Long = 0L,
    var maxCounterRounds: Int = 2,
    var lastVisitorMessageAtMs: Long = 0L,
    var lastOurChatAtMs: Long = 0L,
    /** When preview trade closed while [pricingPending] > 0. */
    var tradeClosedWhilePricingAtMs: Long = 0L,
    /** Next scheduled "still pricing" hold line (0 = not armed). */
    var pricingHoldNextAtMs: Long = 0L,
    var pricingHoldSentCount: Int = 0,
    /** No ping / LLM follow-up before this time (opening grace). */
    var openingQuietUntilMs: Long = 0L,
) {
    fun itemCount(): Int = items.size

    fun hasIntakeFingerprint(fingerprint: String): Boolean =
        fingerprint in intakeFingerprints ||
            items.any {
                TradeItemFingerprint.sameExact(it.fingerprint, fingerprint, it.details, it.details)
            }

    fun markIntakeFingerprint(fingerprint: String): Boolean =
        intakeFingerprints.add(fingerprint)
}

/**
 * Player-linked trade sessions for `/drift lowball start`: one active negotiator, queued intakes for others.
 */
object IslandTradeSessionManager {
    @Volatile
    var activeSession: IslandTradeSession? = null

    private val queuedByPlayer = LinkedHashMap<String, IslandTradeSession>()
    private val queueOrder = ArrayDeque<String>()

    fun reset() {
        activeSession = null
        queuedByPlayer.clear()
        queueOrder.clear()
        IslandNegotiationChat.endSession()
        IslandTradeCompletion.reset()
    }

    fun peekPendingPartner(): String? = IslandChatMonitor.peekPendingTradeFrom()

    fun consumePendingPartner(): String? = IslandChatMonitor.consumePendingTradeFrom()

    fun shouldAutoAcceptTradeFrom(playerName: String): Boolean {
        if (!LowballStartLoop.isRunning()) return false
        val active = activeSession
        if (active != null && active.phase == IslandSessionPhase.COMPLETING) {
            return active.playerName.equals(playerName, ignoreCase = true)
        }
        val pending = IslandChatMonitor.peekPendingTradeFrom()
        if (pending != null && pending.equals(playerName, ignoreCase = true)) {
            return true
        }
        return false
    }

    /** Only process trade GUI for the player we are buying from (or queued intake). */
    fun shouldProcessTradeFrom(partner: String): Boolean {
        val active = activeSession ?: return true
        if (active.phase == IslandSessionPhase.COMPLETING) {
            return active.playerName.equals(partner, ignoreCase = true)
        }
        if (active.phase in negotiatingPhases && !active.playerName.equals(partner, ignoreCase = true)) {
            return queuedByPlayer.containsKey(partner.lowercase())
        }
        return true
    }

    fun sessionSummary(session: IslandTradeSession): String {
        val b = session.bundle
        val price = session.agreedPrice?.let { CoinFormat.formatPlain(it) }
            ?: b?.let { "${CoinFormat.formatPlain(it.totalFirstOffer)}–${CoinFormat.formatPlain(it.totalMaxOffer)}" }
            ?: "pricing…"
        val items = b?.itemLabel ?: session.items.firstOrNull()?.details?.displayName ?: "—"
        return "${session.playerName}: $items @ $price (${session.phase})"
    }

    fun onTradeOpened(partner: String): IslandTradeSession {
        val active = activeSession
        if (active != null && active.phase == IslandSessionPhase.COMPLETING &&
            !active.playerName.equals(partner, ignoreCase = true)
        ) {
            return active
        }
        if (active != null && active.playerName.equals(partner, ignoreCase = true)) {
            if (active.phase !in setOf(
                    IslandSessionPhase.COMPLETING,
                    IslandSessionPhase.DONE,
                    IslandSessionPhase.NEGOTIATING,
                )
            ) {
                active.phase = IslandSessionPhase.INTAKE
            }
            return active
        }
        val sessionId = UUID.randomUUID().toString().take(12)
        val session = IslandTradeSession(
            sessionId = sessionId,
            playerName = partner,
            phase = IslandSessionPhase.INTAKE,
            pricingFailures = 0,
        )
        if (active != null && active.phase in negotiatingPhases) {
            session.phase = IslandSessionPhase.QUEUED
            enqueueQueued(session)
            return session
        }
        activeSession = session
        return session
    }

    fun sessionForPartner(partner: String): IslandTradeSession? {
        val active = activeSession
        if (active != null && active.playerName.equals(partner, ignoreCase = true)) return active
        return queuedByPlayer[partner.lowercase()]
    }

    fun sessionById(sessionId: String): IslandTradeSession? {
        activeSession?.takeIf { it.sessionId == sessionId }?.let { return it }
        return queuedByPlayer.values.firstOrNull { it.sessionId == sessionId }
    }

    fun isNegotiatingWith(playerName: String): Boolean {
        val s = activeSession ?: return false
        return s.playerName.equals(playerName, ignoreCase = true) &&
            s.phase in negotiatingPhases
    }

    fun isActiveVisitor(playerName: String): Boolean {
        val s = activeSession ?: return false
        if (!s.playerName.equals(playerName, ignoreCase = true)) return false
        return s.phase !in setOf(
            IslandSessionPhase.QUEUED,
            IslandSessionPhase.DONE,
            IslandSessionPhase.DECLINED,
        )
    }

    /** Active buyer session with priced bundle — visitor chat should go to the negotiator. */
    fun shouldRouteVisitorChat(playerName: String): Boolean {
        if (!isActiveVisitor(playerName)) return false
        return activeSession?.bundle != null
    }

    fun isWaitingPlayer(playerName: String): Boolean =
        queuedByPlayer.containsKey(playerName.lowercase())

    fun activePlayerName(): String? = activeSession?.playerName

    fun queuedCount(): Int = queuedByPlayer.size

    fun queuedSessions(): List<IslandTradeSession> =
        queueOrder.mapNotNull { queuedByPlayer[it] }

    private fun enqueueQueued(session: IslandTradeSession) {
        val key = session.playerName.lowercase()
        queuedByPlayer[key] = session
        if (key !in queueOrder) {
            queueOrder.addLast(key)
        }
    }

    private fun removeQueued(playerName: String) {
        val key = playerName.lowercase()
        queuedByPlayer.remove(key)
        queueOrder.remove(key)
    }

    fun onItemPricingStarted(session: IslandTradeSession) {
        session.pricingPending++
        session.phase = IslandSessionPhase.PRICING
    }

    fun onItemPriced(session: IslandTradeSession, row: SessionPricedItem) {
        session.pricingPending = (session.pricingPending - 1).coerceAtLeast(0)
        val idx = session.items.indexOfFirst {
            TradeItemFingerprint.sameExact(it.fingerprint, row.fingerprint, it.details, row.details)
        }
        if (idx >= 0) {
            session.items[idx] = row
        } else {
            session.items += row
        }
        finalizePricingIfDone(session)
    }

    fun onItemExcluded(session: IslandTradeSession, details: TradeItemAttributes.ItemDetails) {
        session.pricingPending = (session.pricingPending - 1).coerceAtLeast(0)
        session.pricingFailures++
        finalizePricingIfDone(session)
    }

    fun onItemPricingFailed(session: IslandTradeSession, reason: String) {
        session.pricingPending = (session.pricingPending - 1).coerceAtLeast(0)
        session.pricingFailures++
        finalizePricingIfDone(session)
    }

    private fun finalizePricingIfDone(session: IslandTradeSession) {
        if (session.pricingPending != 0) return
        if (session.pricingFailures > 0 || session.items.isEmpty()) {
            declineWithNty(session, closeTrade = true)
            return
        }
        val raw = BundleOfferCalculator.computeFromItems(session.items) ?: run {
            declineWithNty(session)
            return
        }
        when (val bounded = OfferValueBounds.apply(raw)) {
            is OfferValueBounds.Result.TooLow -> handleBelowMinBounds(session, bounded)
            is OfferValueBounds.Result.Accepted -> {
                session.bundle = bounded.bundle
                session.pricingHoldNextAtMs = 0L
                maybeScheduleNegotiateAfterPricing(session)
            }
        }
    }

    /** Pricing finished after preview trade already closed — start post-close wait. */
    private fun maybeScheduleNegotiateAfterPricing(session: IslandTradeSession) {
        if (session.phase == IslandSessionPhase.QUEUED) return
        if (session.phase in setOf(
                IslandSessionPhase.NEGOTIATING,
                IslandSessionPhase.POST_CLOSE_WAIT,
                IslandSessionPhase.COMPLETING,
                IslandSessionPhase.AGREED,
            )
        ) {
            return
        }
        if (activeSession?.sessionId != session.sessionId) return
        if (TradeGuiAutomation.isTradeOpen()) return
        schedulePostCloseNegotiate(session)
    }

    fun onVisitorLeftIsland(playerName: String) {
        if (!LowballStartLoop.isRunning()) return
        val active = activeSession
        if (active != null && active.playerName.equals(playerName, ignoreCase = true)) {
            when (active.phase) {
                IslandSessionPhase.NEGOTIATING,
                IslandSessionPhase.POST_CLOSE_WAIT,
                IslandSessionPhase.PRICING,
                IslandSessionPhase.INTAKE,
                -> abandonSession(active, chatLine = null)
                IslandSessionPhase.COMPLETING -> IslandTradeCompletion.onPartnerLeft(active)
                else -> {}
            }
        }
        removeQueued(playerName)
        if (IslandVisitorTracker.visitorCount() == 0 && queuedCount() == 0) {
            LowballStartLoop.requestReturnToHub("visitor_left")
        }
    }

    private fun abandonSession(session: IslandTradeSession, chatLine: String?) {
        if (session.phase == IslandSessionPhase.DECLINED || session.phase == IslandSessionPhase.DONE) return
        IslandNegotiationChat.endSession()
        if (!chatLine.isNullOrBlank() && SkyBlockLocationDetector.isOnPrivateIsland()) {
            ClientActions.sendChat(PlayerFacingChat.publicLine(chatLine))
        }
        session.phase = IslandSessionPhase.DECLINED
        if (activeSession?.sessionId == session.sessionId) {
            finishActiveAndPromote()
        }
    }

    fun onExcludedVisitorChat(playerName: String) {
        if (!LowballStartLoop.isRunning()) return
        if (!SkyBlockLocationDetector.isOnPrivateIsland()) return
        ClientActions.sendChat(PlayerFacingChat.publicLine(LowballExcludeList.declineLine()))
        val session = activeSession
        if (session != null && session.playerName.equals(playerName, ignoreCase = true)) {
            session.phase = IslandSessionPhase.DECLINED
            IslandNegotiationChat.endSession()
            finishActiveAndPromote()
        }
    }

    fun declineWithNty(session: IslandTradeSession, closeTrade: Boolean = false) {
        if (session.phase == IslandSessionPhase.DECLINED) return
        if (session.phase == IslandSessionPhase.QUEUED) {
            removeQueued(session.playerName)
            return
        }
        val line = PlayerFacingChat.sanitize(LowballExcludeList.declineLine())
        if (line.isNotBlank() && SkyBlockLocationDetector.isOnPrivateIsland()) {
            ClientActions.sendChat(PlayerFacingChat.publicLine(line))
        }
        session.phase = IslandSessionPhase.DECLINED
        IslandNegotiationChat.endSession()
        if (closeTrade) {
            LowballIslandTradeHandler.requestCloseTradeSoon(session.sessionId)
        }
        if (activeSession?.sessionId == session.sessionId) {
            finishActiveAndPromote()
        }
    }

    private fun handleBelowMinBounds(session: IslandTradeSession, rejected: OfferValueBounds.Result.TooLow) {
        if (session.phase == IslandSessionPhase.QUEUED) {
            removeQueued(session.playerName)
            return
        }
        val line = PlayerFacingChat.sanitize(OfferValueBounds.declineChatLine(rejected.anchor, rejected.minCoins))
        if (line.isNotBlank() && SkyBlockLocationDetector.isOnPrivateIsland()) {
            ClientActions.sendChat(PlayerFacingChat.publicLine(line))
        }
        session.phase = IslandSessionPhase.DECLINED
        if (activeSession?.sessionId == session.sessionId) {
            finishActiveAndPromote()
        }
    }

    /** Arm rotating hold chat after preview trade closes while anchor pricing is still running. */
    fun armPricingHold(session: IslandTradeSession) {
        if (session.pricingPending <= 0 || session.bundle != null) return
        if (LowballTradeTiming.pricingHoldDelayMs() <= 0L) return
        if (session.pricingHoldNextAtMs > 0L) return
        val now = System.currentTimeMillis()
        session.tradeClosedWhilePricingAtMs = now
        session.pricingHoldNextAtMs = now + LowballTradeTiming.pricingHoldDelayMs()
    }

    fun schedulePostCloseNegotiate(session: IslandTradeSession) {
        if (session.phase == IslandSessionPhase.QUEUED) return
        if (session.phase in setOf(
                IslandSessionPhase.NEGOTIATING,
                IslandSessionPhase.COMPLETING,
                IslandSessionPhase.AGREED,
            )
        ) {
            return
        }
        val bundle = session.bundle ?: return
        if (OfferValueBounds.apply(bundle) is OfferValueBounds.Result.TooLow) {
            handleBelowMinBounds(session, OfferValueBounds.Result.TooLow(bundle.totalAnchor, OfferValueBounds.minCoins()))
            return
        }
        session.postCloseNegotiateAtMs = System.currentTimeMillis() + LowballTradeTiming.postCloseChatDelayMs()
        if (session.phase != IslandSessionPhase.NEGOTIATING) {
            session.phase = IslandSessionPhase.POST_CLOSE_WAIT
        }
    }

    fun tickNegotiation(): String? {
        val session = activeSession ?: return promoteQueuedStatus()
        tickPricingHold(session)?.let { return it }
        if (session.phase == IslandSessionPhase.POST_CLOSE_WAIT) {
            if (System.currentTimeMillis() >= session.postCloseNegotiateAtMs) {
                beginNegotiation(session)
            }
            return "Chat in ${secsUntil(session.postCloseNegotiateAtMs)}…"
        }
        if (session.phase == IslandSessionPhase.NEGOTIATING) {
            maybePing(session)
            return IslandTradeCompletion.statusMessage()
                ?: "Negotiating with ${session.playerName}…"
        }
        if (session.phase == IslandSessionPhase.COMPLETING) {
            IslandTradeCompletion.tick(session)
            return IslandTradeCompletion.statusMessage() ?: "Completing trade…"
        }
        return null
    }

    fun onVisitorAgreed(playerName: String, offeredPrice: Double?) {
        val session = activeSession ?: return
        if (!session.playerName.equals(playerName, ignoreCase = true)) return
        val bundle = session.bundle ?: return
        val max = bundle.totalMaxOffer
        session.agreedPrice = (offeredPrice?.takeIf { it > 0.0 } ?: bundle.totalFirstOffer).coerceAtMost(max)
        session.phase = IslandSessionPhase.COMPLETING
        IslandNegotiationChat.endSession()
        IslandChatMonitor.clearPendingTradeFrom()
        IslandTradeCompletion.begin(session)
    }

    fun onVisitorDeclined(playerName: String) {
        val session = activeSession ?: return
        if (!session.playerName.equals(playerName, ignoreCase = true)) return
        session.phase = IslandSessionPhase.DECLINED
        IslandNegotiationChat.endSession()
        finishActiveAndPromote()
    }

    fun onCompletionFailed(playerName: String, reason: String) {
        val session = activeSession ?: return
        if (!session.playerName.equals(playerName, ignoreCase = true)) return
        IslandSessionLogDatabase.event("completion_failed", playerName, mapOf("reason" to reason.take(120)))
        session.phase = IslandSessionPhase.DECLINED
        IslandNegotiationChat.endSession()
        finishActiveAndPromote()
    }

    fun onTradeCompleted(playerName: String) {
        IslandTradeCompletion.onTradeCompleted(playerName)
    }

    fun buildPriceEstimate(session: IslandTradeSession): PriceEstimate {
        val b = session.bundle
        if (b == null) {
            return PriceEstimate(
                fairValue = 0.0,
                source = PriceSource.UNKNOWN,
                confidence = PricingConfidence.UNKNOWN,
                internalId = null,
                blockReason = PricingBlockReason.AI_UNAVAILABLE,
            )
        }
        val min = OfferValueBounds.minCoins()
        if (min > 0L && b.totalAnchor < min) {
            return PriceEstimate(
                fairValue = b.totalAnchor,
                source = PriceSource.AI_VECTOR,
                confidence = PricingConfidence.MEDIUM,
                internalId = b.items.firstOrNull()?.details?.internalId,
                anchorPrice = b.totalAnchor,
                blockReason = PricingBlockReason.BELOW_MIN_VALUE,
                notes = listOf("anchor below min ${CoinFormat.formatPlain(min.toDouble())}"),
            )
        }
        val notes = mutableListOf<String>()
        val maxPay = OfferValueBounds.maxPayCoins()
        if (maxPay > 0L) {
            notes += "max pay cap ${CoinFormat.formatPlain(maxPay.toDouble())}"
        }
        return PriceEstimate(
            fairValue = b.totalAnchor,
            source = PriceSource.AI_VECTOR,
            confidence = PricingConfidence.MEDIUM,
            internalId = b.items.firstOrNull()?.details?.internalId,
            anchorPrice = b.totalAnchor,
            blockReason = PricingBlockReason.NONE,
            notes = notes,
        )
    }

    fun onVisitorChat(playerName: String, text: String) {
        if (!isActiveVisitor(playerName)) return
        val session = activeSession ?: return
        if (session.bundle == null) {
            session.pendingVisitorMessages.add(text)
            return
        }
        if (session.phase == IslandSessionPhase.POST_CLOSE_WAIT) {
            session.pendingVisitorMessages.add(text)
            session.postCloseNegotiateAtMs = 0L
            beginNegotiation(session)
            return
        }
        if (session.phase == IslandSessionPhase.NEGOTIATING) {
            IslandNegotiationChat.onVisitorMessage(playerName, text)
            IslandSessionLogDatabase.event("visitor_chat", playerName, mapOf("text" to text.take(200)))
        }
    }

    fun handleInterruptChat(waitingPlayer: String, text: String) {
        val active = activeSession?.playerName ?: return
        IslandNegotiationChat.sendInterruptReply(waitingPlayer, active, text)
    }

    private fun beginNegotiation(session: IslandTradeSession) {
        if (session.phase == IslandSessionPhase.NEGOTIATING ||
            session.phase == IslandSessionPhase.COMPLETING ||
            session.phase == IslandSessionPhase.AGREED
        ) {
            return
        }
        val bundle = session.bundle
        if (bundle == null) {
            declineWithNty(session, closeTrade = true)
            return
        }
        when (val check = OfferValueBounds.apply(bundle)) {
            is OfferValueBounds.Result.TooLow -> {
                handleBelowMinBounds(session, check)
                return
            }
            is OfferValueBounds.Result.Accepted -> session.bundle = check.bundle
        }
        val openingMode = NegotiationPlaybook.openingModeFromConfig()
        val priceLineOpening = openingMode == NegotiationPlaybook.OpeningMode.PRICE_LINE
        session.phase = IslandSessionPhase.NEGOTIATING
        session.negotiateStartedAtMs = System.currentTimeMillis()
        session.openingWasPriceLine = priceLineOpening
        session.currentOurOffer = if (priceLineOpening) bundle.totalFirstOffer else null
        session.negotiatorRound = 0
        session.lastVisitorAsk = null
        session.visitorFirmCount = 0
        session.offerFirstAskCount = 0
        session.awaitingVisitorCounter = false
        session.idleKickAtMs = 0L
        session.maxCounterRounds = 2
        session.openingSent = false
        session.pingSent = false
        session.lastOurChatAtMs = 0L
        session.lastVisitorMessageAtMs = 0L
        session.openingQuietUntilMs = System.currentTimeMillis() +
            ConfigManager.config.islandLowball.negotiatorOpeningGraceMs.coerceIn(5_000L, 120_000L)
        session.negotiatorHistory.clear()
        session.lastNegotiatorLine = null

        val estimate = buildPriceEstimate(session)
        val marketEvidence = MarketEvidence.mergeForBundle(session.items)
        val offer = bundle.toLowballOffer()
        val pending = session.pendingVisitorMessages.toList()
        session.pendingVisitorMessages.clear()

        IslandNegotiationChat.startSession(
            tradeSessionId = session.sessionId,
            visitorName = session.playerName,
            itemName = bundle.itemLabel,
            estimate = estimate,
            offer = offer,
            bundle = bundle,
            marketEvidence = marketEvidence,
        )
        IslandNegotiationChat.sendOpening {
            for (msg in pending) {
                IslandNegotiationChat.onVisitorMessage(session.playerName, msg)
            }
        }
    }

    private fun tickPricingHold(session: IslandTradeSession): String? {
        if (!LowballStartLoop.isRunning()) return null
        if (session.bundle != null || session.pricingPending <= 0) return null
        if (session.phase in setOf(
                IslandSessionPhase.DECLINED,
                IslandSessionPhase.DONE,
                IslandSessionPhase.QUEUED,
            )
        ) {
            return null
        }
        if (session.pricingHoldNextAtMs <= 0L) return null
        val now = System.currentTimeMillis()
        if (now < session.pricingHoldNextAtMs) {
            return "Pricing… hold in ${secsUntil(session.pricingHoldNextAtMs)}s"
        }
        sendPricingHoldLine(session)
        session.pricingHoldSentCount++
        session.pricingHoldNextAtMs = now + LowballTradeTiming.pricingHoldRepeatMs()
        return "Pricing hold → ${session.playerName}"
    }

    private fun sendPricingHoldLine(session: IslandTradeSession) {
        val messages = ConfigManager.config.islandLowball.pricingHoldMessages
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (messages.isEmpty()) return
        val body = messages[session.pricingHoldSentCount % messages.size]
        sendVisitorLine(session, body)
        IslandSessionLogDatabase.event(
            "pricing_hold",
            session.playerName,
            mapOf("line" to body.take(80), "count" to session.pricingHoldSentCount + 1),
        )
    }

    private fun sendVisitorLine(session: IslandTradeSession, body: String) {
        if (!SkyBlockLocationDetector.isOnPrivateIsland()) return
        val line = PlayerFacingChat.sanitize(body)
        if (line.isBlank()) return
        val cfg = ConfigManager.config.islandLowball
        if (cfg.negotiatorUsePublicChat) {
            ClientActions.sendChat(PlayerFacingChat.publicLine(line))
        } else {
            ClientActions.sendChat(PlayerFacingChat.msgCommand(session.playerName, line))
        }
        session.lastOurChatAtMs = System.currentTimeMillis()
    }

    private fun maybePing(session: IslandTradeSession) {
        val now = System.currentTimeMillis()
        val cfg = ConfigManager.config.islandLowball
        val visitorPresent = IslandVisitorTracker.hasVisitor(session.playerName)

        if (!visitorPresent) {
            abandonSession(session, chatLine = null)
            if (IslandVisitorTracker.visitorCount() == 0 && queuedCount() == 0) {
                LowballStartLoop.requestReturnToHub("visitor_left")
            }
            return
        }

        if (session.awaitingVisitorCounter && session.idleKickAtMs > 0L && now >= session.idleKickAtMs) {
            abandonSession(session, chatLine = null)
            if (IslandVisitorTracker.visitorCount() == 0 && queuedCount() == 0) {
                LowballStartLoop.requestReturnToHub("idle_timeout")
            }
            return
        }

        if (now - session.negotiateStartedAtMs > cfg.negotiateTimeoutSeconds * 1000L) {
            val line = if (visitorPresent) "gotta hop" else null
            abandonSession(session, chatLine = line)
            if (!visitorPresent || IslandVisitorTracker.visitorCount() == 0 && queuedCount() == 0) {
                LowballStartLoop.requestReturnToHub("negotiate_timeout")
            }
            return
        }

        val pingDelay = LowballTradeTiming.chatPingDelayMs()
        if (pingDelay <= 0L) return
        if (!session.openingSent || session.pingSent) return
        if (now < session.openingQuietUntilMs) return
        val lastOur = session.lastOurChatAtMs
        if (lastOur <= 0L) return
        if (session.lastVisitorMessageAtMs >= lastOur) return
        if (now - lastOur < pingDelay) return
        session.pingSent = true
        IslandNegotiationChat.sendPing(session.playerName)
    }

    fun shouldNotifyItemSaved(session: IslandTradeSession, fingerprint: String): Boolean =
        session.notifiedSaveFingerprints.add(fingerprint)

    fun finishActiveAndPromote() {
        val done = activeSession
        activeSession = null
        if (done != null) {
            removeQueued(done.playerName)
        }
        promoteNext()
        if (activeSession == null && queuedCount() == 0 && IslandVisitorTracker.visitorCount() == 0) {
            LowballStartLoop.requestReturnToHub("session_done")
        }
    }

    private fun promoteNext() {
        while (queueOrder.isNotEmpty()) {
            val key = queueOrder.first()
            val next = queuedByPlayer[key]
            if (next == null) {
                queueOrder.removeFirst()
                continue
            }
            if (next.phase != IslandSessionPhase.QUEUED || next.bundle == null) {
                removeQueued(next.playerName)
                continue
            }
            removeQueued(next.playerName)
            activeSession = next
            next.phase = IslandSessionPhase.POST_CLOSE_WAIT
            next.postCloseNegotiateAtMs = System.currentTimeMillis() + LowballTradeTiming.postCloseChatDelayMs()
            return
        }
    }

    private fun promoteQueuedStatus(): String? {
        val q = queuedByPlayer.size
        if (q == 0) return null
        return "$q player(s) queued"
    }

    private val negotiatingPhases = setOf(
        IslandSessionPhase.POST_CLOSE_WAIT,
        IslandSessionPhase.NEGOTIATING,
        IslandSessionPhase.AGREED,
        IslandSessionPhase.COMPLETING,
    )

    private fun secsUntil(atMs: Long): Long =
        ((atMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
}

object NegotiatorApiCheck {
    fun isReady(): Boolean {
        val cfg = ConfigManager.config.aiPricing
        return !cfg.enabled || cfg.apiKey.isNotBlank()
    }

    fun statusLine(): String {
        val cfg = ConfigManager.config.aiPricing
        return when {
            !cfg.enabled -> "§7playbook (AI off)"
            cfg.apiKey.isBlank() -> "§eplaybook only §7(AI on, no key)"
            else -> "§aAI + playbook §7(${cfg.negotiatorModel})"
        }
    }
}
