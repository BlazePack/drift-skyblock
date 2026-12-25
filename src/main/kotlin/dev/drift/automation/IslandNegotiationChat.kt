package dev.drift.automation

import dev.drift.config.ConfigManager
import dev.drift.data.ai.NegotiationPlaybook
import dev.drift.data.ai.NegotiatorAction
import dev.drift.data.ai.NegotiatorAiClient
import dev.drift.data.ai.NegotiatorTurn
import dev.drift.data.pricing.BundleOfferResult
import dev.drift.data.pricing.LowballOffer
import dev.drift.data.pricing.MarketEvidence
import dev.drift.data.pricing.PriceEstimate
import dev.drift.hypixel.SkyBlockLocationDetector
import dev.drift.util.backgroundWorker
import net.minecraft.client.Minecraft
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Multi-turn negotiator for `/drift lowball start`: playbook-first, LLM fallback, public island chat.
 */
object IslandNegotiationChat {
    private val log = LoggerFactory.getLogger("drift-negotiation")
    private val executor = backgroundWorker("drift-negotiator")
    private val llmBusy = AtomicBoolean(false)

    @Volatile
    private var tradeSessionId: String? = null

    @Volatile
    private var visitorName: String? = null

    /** Incremented on start/end — stale delayed sends check this before posting chat. */
    private val sessionEpoch = AtomicInteger(0)

    private var itemName: String = ""
    private var estimate: PriceEstimate? = null
    private var offer: LowballOffer? = null
    private var bundle: BundleOfferResult? = null
    private var marketEvidence: MarketEvidence? = null
    private var afterFirstCounter: (() -> Unit)? = null
    private var revealBundleDiscount: Boolean = false

    /** False until the opening line has actually been sent (after typing delay). */
    @Volatile
    private var openingDelivered: Boolean = false

    @Volatile
    private var lastReplyAtMs: Long = 0L

    private val inboundBeforeOpening = ConcurrentLinkedQueue<String>()
    private val llmBacklog = ConcurrentLinkedQueue<String>()

    /** For a live update: drop everything queued for this session. */
    fun shutDown() {
        sessionEpoch.incrementAndGet()
        executor.shutdownNow()
    }

    fun isActiveFor(playerName: String): Boolean =
        tradeSessionId != null && visitorName.equals(playerName, ignoreCase = true)

    fun startSession(
        tradeSessionId: String,
        visitorName: String,
        itemName: String,
        estimate: PriceEstimate,
        offer: LowballOffer? = null,
        bundle: BundleOfferResult? = null,
        marketEvidence: MarketEvidence? = null,
        afterFirstCounter: () -> Unit = {},
    ) {
        endSession()
        sessionEpoch.incrementAndGet()
        this.tradeSessionId = tradeSessionId
        this.visitorName = visitorName
        this.itemName = itemName
        this.estimate = estimate
        this.offer = offer
        this.bundle = bundle
        this.marketEvidence = marketEvidence
        this.afterFirstCounter = afterFirstCounter
        this.revealBundleDiscount = false
        this.openingDelivered = false
        this.lastReplyAtMs = 0L
        inboundBeforeOpening.clear()
        llmBacklog.clear()
    }

    fun endSession() {
        sessionEpoch.incrementAndGet()
        tradeSessionId = null
        visitorName = null
        itemName = ""
        estimate = null
        offer = null
        bundle = null
        marketEvidence = null
        afterFirstCounter = null
        revealBundleDiscount = false
        openingDelivered = false
        llmBusy.set(false)
        inboundBeforeOpening.clear()
        llmBacklog.clear()
    }

    fun sendOpening(onSent: (() -> Unit)? = null) {
        val session = IslandTradeSessionManager.sessionById(tradeSessionId ?: return) ?: return
        val off = offer ?: session.bundle?.toLowballOffer() ?: return
        val opening = NegotiationPlaybook.openingTurn(itemName, off)
        applyHandleResult(session, opening)
        val epoch = sessionEpoch.get()
        dispatchTurn(opening.turn, epoch) {
            openingDelivered = true
            session.openingSent = true
            session.lastOurChatAtMs = System.currentTimeMillis()
            flushInboundBeforeOpening(session.playerName)
            onSent?.invoke()
        }
    }

    fun sendPing(visitorName: String) {
        if (!isActiveFor(visitorName)) return
        val session = IslandTradeSessionManager.activeSession ?: return
        val off = offer ?: session.bundle?.toLowballOffer() ?: return
        if (!IslandVisitorTracker.hasVisitor(visitorName)) return
        val now = System.currentTimeMillis()
        if (now < session.openingQuietUntilMs) return
        // Still waiting for them to counter after "offer" — don't ping or drop a price.
        if (session.currentOurOffer == null &&
            NegotiationPlaybook.openingModeFromConfig() == NegotiationPlaybook.OpeningMode.OFFER
        ) {
            return
        }
        val epoch = sessionEpoch.get()
        dispatchTurn(NegotiatorTurn("?", NegotiatorAction.CHAT), epoch)
    }

    fun sendInterruptReply(waitingPlayer: String, activePlayer: String, visitorMessage: String) {
        val epoch = sessionEpoch.get()
        executor.execute {
            val turn = NegotiatorAiClient.converseInterrupt(
                waitingPlayer = waitingPlayer,
                activePlayer = activePlayer,
                visitorMessage = visitorMessage,
                recentChat = IslandChatMonitor.recentIslandChatLines(),
            ) ?: NegotiatorTurn("one sec", NegotiatorAction.CHAT)
            scheduleOnMain {
                if (sessionEpoch.get() != epoch) return@scheduleOnMain
                sendChatLine(turn.message)
            }
        }
    }

    fun onVisitorMessage(playerName: String, text: String) {
        if (!isActiveFor(playerName)) return
        val session = IslandTradeSessionManager.activeSession ?: return
        if (session.sessionId != tradeSessionId) return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        if (!openingDelivered) {
            inboundBeforeOpening.add(trimmed)
            return
        }

        processVisitorMessage(session, trimmed)
    }

    private fun flushInboundBeforeOpening(playerName: String) {
        while (true) {
            val msg = inboundBeforeOpening.poll() ?: break
            val session = IslandTradeSessionManager.activeSession ?: return
            if (session.sessionId != tradeSessionId) return
            processVisitorMessage(session, msg)
        }
    }

    private fun processVisitorMessage(session: IslandTradeSession, trimmed: String) {
        val off = offer ?: session.bundle?.toLowballOffer() ?: return

        session.lastVisitorMessageAtMs = System.currentTimeMillis()
        session.pingSent = false
        session.awaitingVisitorCounter = false
        session.idleKickAtMs = 0L

        val parsedAsk = NegotiationPlaybook.parseCoinsWithContext(
            trimmed,
            estimate?.anchorPrice ?: off.fairValue,
        )
        if (parsedAsk != null && parsedAsk > off.suggestedOffer) {
            session.lastVisitorAsk = parsedAsk
            session.maxCounterRounds = NegotiationPlaybook.maxCounterRoundsForAsk(
                parsedAsk,
                playbookState(session, off),
            )
        }

        session.negotiatorHistory.add(NegotiatorAiClient.ChatMessage("user", trimmed))

        val state = playbookState(session, off)
        NegotiationPlaybook.handleVisitorMessage(trimmed, state, itemName, off)?.let { result ->
            applyHandleResult(session, result)
            dispatchTurn(result.turn, sessionEpoch.get())
            drainLlmBacklog()
            return
        }

        if (System.currentTimeMillis() < session.openingQuietUntilMs &&
            !NegotiationPlaybook.shouldEngageLlm(trimmed, state)
        ) {
            return
        }
        if (!NegotiationPlaybook.shouldEngageLlm(trimmed, state)) {
            return
        }

        if (!llmBusy.compareAndSet(false, true)) {
            llmBacklog.add(trimmed)
            return
        }
        runLlmTurn(session, off, trimmed)
    }

    private fun runLlmTurn(session: IslandTradeSession, off: LowballOffer, triggerMessage: String) {
        val est = estimate ?: IslandTradeSessionManager.buildPriceEstimate(session)
        val epoch = sessionEpoch.get()
        executor.execute {
            try {
                val turn = NegotiatorAiClient.converse(
                    itemName = itemName,
                    estimate = est,
                    offer = off,
                    history = session.negotiatorHistory.toList(),
                    opening = false,
                    recentChat = IslandChatMonitor.recentIslandChatLines(),
                    bundle = bundle,
                    revealBundleDiscount = revealBundleDiscount,
                    visitorName = session.playerName,
                    negotiation = playbookState(session, off),
                    marketEvidence = marketEvidence,
                )
                scheduleOnMain { active ->
                    llmBusy.set(false)
                    val current = active ?: return@scheduleOnMain
                    if (!sessionStillActive(current, epoch)) return@scheduleOnMain
                    if (turn != null) {
                        applyTurnSideEffects(current, turn, off)
                        dispatchTurn(turn, epoch)
                    }
                    drainLlmBacklog()
                }
            } catch (e: Exception) {
                log.warn("Negotiator LLM failed for: {}", triggerMessage.take(80), e)
                scheduleOnMain {
                    llmBusy.set(false)
                    val fallback = NegotiationPlaybook.fallbackCounterTurn(
                        itemName,
                        off,
                        session.negotiatorHistory.toList(),
                        playbookState(session, off),
                    )
                    val active = IslandTradeSessionManager.activeSession
                    if (active != null && sessionStillActive(active, epoch)) {
                        dispatchTurn(fallback, epoch)
                    }
                    drainLlmBacklog()
                }
            }
        }
    }

    private fun drainLlmBacklog() {
        if (!llmBusy.compareAndSet(false, true)) return
        val session = IslandTradeSessionManager.activeSession ?: run {
            llmBusy.set(false)
            return
        }
        if (session.sessionId != tradeSessionId) {
            llmBusy.set(false)
            llmBacklog.clear()
            return
        }
        val next = llmBacklog.poll()
        if (next == null) {
            llmBusy.set(false)
            return
        }
        val off = offer ?: session.bundle?.toLowballOffer()
        if (off == null) {
            llmBusy.set(false)
            return
        }
        runLlmTurn(session, off, next)
    }

    fun computeReplyDelayMs(message: String): Long {
        val cfg = ConfigManager.config.islandLowball
        val words = message.trim().split(Regex("""\s+""")).count { it.isNotBlank() }
        val sentences = message.count { it == '.' || it == '?' || it == '!' }.coerceAtLeast(1)
        val raw = cfg.negotiatorTypingBaseMs +
            words * cfg.negotiatorTypingMsPerWord +
            sentences * cfg.negotiatorTypingMsPerSentence
        return raw.coerceIn(cfg.negotiatorTypingMinMs, cfg.negotiatorTypingMaxMs)
    }

    private fun applyHandleResult(session: IslandTradeSession, result: NegotiationPlaybook.HandleResult) {
        result.newOurOffer?.let {
            session.currentOurOffer = it
            session.openingWasPriceLine = true
        }
        if (result.incrementCounter) {
            session.negotiatorRound++
            session.visitorHasCountered = true
            if (!revealBundleDiscount) {
                revealBundleDiscount = true
                afterFirstCounter?.invoke()
            }
        }
        if (result.awaitingCounter) {
            session.awaitingVisitorCounter = true
            session.idleKickAtMs = System.currentTimeMillis() +
                ConfigManager.config.islandLowball.negotiatorIdleKickMs.coerceIn(10_000L, 600_000L)
        }
        if (result.incrementOfferFirstAsk) {
            session.offerFirstAskCount++
        }
    }

    private fun applyTurnSideEffects(session: IslandTradeSession, turn: NegotiatorTurn, off: LowballOffer) {
        when (turn.action) {
            NegotiatorAction.AGREED -> {
                val agreed = turn.agreedPrice ?: session.currentOurOffer ?: off.suggestedOffer
                session.agreedPrice = agreed.coerceAtMost(off.maxOffer)
            }
            NegotiatorAction.CHAT -> {
                NegotiationPlaybook.parseCoinsFromText(turn.message)?.let { parsed ->
                    if (parsed in off.suggestedOffer..off.maxOffer) {
                        session.currentOurOffer = parsed
                        session.openingWasPriceLine = true
                    }
                }
            }
            else -> {}
        }
    }

    private fun dispatchTurn(turn: NegotiatorTurn, epoch: Int, onSent: (() -> Unit)? = null) {
        val session = IslandTradeSessionManager.sessionById(tradeSessionId ?: return) ?: return
        when (turn.action) {
            NegotiatorAction.CHAT -> {
                val msg = turn.message.trim()
                if (msg.isNotEmpty()) {
                    enqueueChat(session, msg, epoch) {
                        session.negotiatorHistory.add(NegotiatorAiClient.ChatMessage("assistant", msg))
                        session.lastNegotiatorLine = msg
                        onSent?.invoke()
                    }
                } else {
                    onSent?.invoke()
                }
            }
            NegotiatorAction.AGREED -> {
                val msg = turn.message.trim().ifBlank { "bet" }
                enqueueChat(session, msg, epoch) {
                    session.negotiatorHistory.add(NegotiatorAiClient.ChatMessage("assistant", msg))
                    val price = turn.agreedPrice ?: session.currentOurOffer ?: offer?.suggestedOffer
                    IslandTradeSessionManager.onVisitorAgreed(session.playerName, price)
                    onSent?.invoke()
                }
            }
            NegotiatorAction.DECLINE -> {
                val msg = turn.message.trim()
                if (msg.isNotEmpty()) {
                    enqueueChat(session, msg, epoch) {
                        IslandTradeSessionManager.onVisitorDeclined(session.playerName)
                        onSent?.invoke()
                    }
                } else {
                    IslandTradeSessionManager.onVisitorDeclined(session.playerName)
                    onSent?.invoke()
                }
            }
        }
    }

    private fun enqueueChat(
        session: IslandTradeSession,
        message: String,
        epoch: Int,
        onSent: (() -> Unit)? = null,
    ) {
        val cfg = ConfigManager.config.islandLowball
        val now = System.currentTimeMillis()
        val cooldownLeft = (lastReplyAtMs + cfg.negotiatorReplyCooldownMs - now).coerceAtLeast(0L)
        val typing = computeReplyDelayMs(message)
        val delay = cooldownLeft + typing
        lastReplyAtMs = now + delay
        scheduleOnMainDelayed(delay, epoch) {
            if (!sessionStillActive(session, epoch)) return@scheduleOnMainDelayed
            if (!SkyBlockLocationDetector.isOnPrivateIsland()) return@scheduleOnMainDelayed
            sendChatLine(message)
            session.lastOurChatAtMs = System.currentTimeMillis()
            onSent?.invoke()
        }
    }

    private fun sendChatLine(body: String) {
        val cfg = ConfigManager.config.islandLowball
        if (PlayerFacingChat.sanitize(body).isBlank()) return
        // Anti-duplicate happens inside publicLine/msgCommand at SEND time, against the
        // last line actually sent — comparing raw turn text produced identical variants.
        if (cfg.negotiatorUsePublicChat) {
            ClientActions.sendChat(PlayerFacingChat.publicLine(body))
        } else {
            val target = visitorName ?: return
            ClientActions.sendChat(PlayerFacingChat.msgCommand(target, body))
        }
    }

    private fun sessionStillActive(session: IslandTradeSession, epoch: Int): Boolean =
        sessionEpoch.get() == epoch && session.sessionId == tradeSessionId

    private fun playbookState(session: IslandTradeSession, off: LowballOffer): NegotiationPlaybook.State =
        NegotiationPlaybook.stateFrom(
            firstOffer = off.suggestedOffer,
            maxOffer = off.maxOffer,
            anchorPrice = estimate?.anchorPrice ?: off.fairValue,
            currentOurOffer = session.currentOurOffer,
            counterRound = session.negotiatorRound,
            maxCounterRounds = session.maxCounterRounds,
            offerFirstAskCount = session.offerFirstAskCount,
            openingMode = NegotiationPlaybook.openingModeFromConfig(),
            openingWasPriceLine = session.openingWasPriceLine,
            awaitingVisitorCounter = session.awaitingVisitorCounter,
        )

    private fun scheduleOnMain(block: (IslandTradeSession?) -> Unit) {
        Minecraft.getInstance().execute {
            block(IslandTradeSessionManager.activeSession)
        }
    }

    private fun scheduleOnMainDelayed(delayMs: Long, epoch: Int, block: () -> Unit) {
        if (delayMs <= 0L) {
            Minecraft.getInstance().execute {
                if (sessionEpoch.get() != epoch) return@execute
                block()
            }
            return
        }
        executor.execute {
            try {
                Thread.sleep(delayMs)
            } catch (_: InterruptedException) {
                return@execute
            }
            Minecraft.getInstance().execute {
                if (sessionEpoch.get() != epoch) return@execute
                block()
            }
        }
    }
}
