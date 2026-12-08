package dev.drift.automation

import dev.drift.compat.displayClientMessage
import dev.drift.config.ConfigManager
import dev.drift.data.pricing.BundleOfferCalculator
import dev.drift.data.pricing.TradeAutomationDatabase
import dev.drift.util.CoinFormat
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import org.slf4j.LoggerFactory

/**
 * After negotiator agrees: `/trade` partner, verify items match priced bundle, enter coins, optional accept.
 */
object IslandTradeCompletion {
    private val log = LoggerFactory.getLogger("drift-trade-complete")

    private enum class Step {
        IDLE,
        SEND_TRADE,
        VERIFY,
        ENTER_COINS,
        TEST_VERIFY_COINS,
        TEST_CANCEL,
        WAIT_ACCEPT,
        ACCEPT,
    }

    private var step = Step.IDLE
    private var stepEnteredMs = 0L
    private var session: IslandTradeSession? = null
    private var statusMsg: String? = null
    private var coinsEntered = false
    private var tradeSendAttempts = 0
    private var firstMismatchAtMs = 0L
    private var mismatchHintSent = false

    private const val MAX_TRADE_SEND_ATTEMPTS = 6

    /** Max time to wait for the visitor to place their item(s) in the trade GUI. */
    private const val ITEM_PLACEMENT_TIMEOUT_MS = 60_000L

    /** Wrong item present: hint after this, only close + re-trade after [MISMATCH_CLOSE_MS]. */
    private const val MISMATCH_HINT_MS = 8_000L
    private const val MISMATCH_CLOSE_MS = 20_000L

    fun isBusy(): Boolean = step != Step.IDLE

    fun reset() {
        step = Step.IDLE
        stepEnteredMs = 0L
        session = null
        statusMsg = null
        coinsEntered = false
        tradeSendAttempts = 0
        firstMismatchAtMs = 0L
        mismatchHintSent = false
    }

    fun begin(active: IslandTradeSession) {
        session = active
        step = Step.SEND_TRADE
        stepEnteredMs = System.currentTimeMillis()
        coinsEntered = false
        tradeSendAttempts = 0
        statusMsg = "Sending /trade ${active.playerName}…"
        ClientActions.sendTradeRequest(active.playerName)
    }

    fun statusMessage(): String? = statusMsg

    fun tick(active: IslandTradeSession) {
        if (session?.sessionId != active.sessionId) return
        if (active.phase != IslandSessionPhase.COMPLETING) return

        val cfg = ConfigManager.config.islandLowball
        val now = System.currentTimeMillis()

        when (step) {
            Step.IDLE -> {}
            Step.SEND_TRADE -> {
                if (TradeGuiAutomation.isTradeOpen()) {
                    tradeSendAttempts = 0
                    enterStep(Step.VERIFY, "Verifying items…")
                    return
                }
                if (now - stepEnteredMs > 8_000L) {
                    tradeSendAttempts++
                    if (tradeSendAttempts >= MAX_TRADE_SEND_ATTEMPTS) {
                        failCompletion(active, "No trade from ${active.playerName} — moving on")
                        return
                    }
                    ClientActions.sendTradeRequest(active.playerName)
                    stepEnteredMs = now
                }
                statusMsg = "Waiting for ${active.playerName} to trade… (${tradeSendAttempts}/$MAX_TRADE_SEND_ATTEMPTS)"
            }
            Step.VERIFY -> {
                if (!TradeGuiAutomation.isTradeOpen()) {
                    enterStep(Step.SEND_TRADE, "Trade closed — resending /trade…")
                    ClientActions.sendTradeRequest(active.playerName)
                    return
                }
                val bundle = active.bundle ?: return
                val stacks = TradeOtherItemPicker.pickAllOtherPlayerItems()

                // The visitor needs time to place item(s) — an empty or partially filled trade
                // is "still placing", never a mismatch. (Old code insta-failed within 2s.)
                if (stacks.size < bundle.items.size) {
                    firstMismatchAtMs = 0L
                    mismatchHintSent = false
                    if (now - stepEnteredMs > ITEM_PLACEMENT_TIMEOUT_MS) {
                        failCompletion(active, "${active.playerName} never placed the item — moving on")
                        return
                    }
                    val waited = (now - stepEnteredMs) / 1000L
                    statusMsg = "Waiting for ${active.playerName} to put item(s) in… (${waited}s)"
                    return
                }

                val check = TradeItemMatcher.verify(bundle.items, stacks)
                if (!check.matches) {
                    if (firstMismatchAtMs == 0L) firstMismatchAtMs = now
                    val mismatchFor = now - firstMismatchAtMs
                    statusMsg = "Item mismatch — ${check.summary}"
                    if (!mismatchHintSent && mismatchFor > MISMATCH_HINT_MS) {
                        mismatchHintSent = true
                        ClientActions.sendChat(PlayerFacingChat.publicLine(check.summary))
                    }
                    if (mismatchFor > MISMATCH_CLOSE_MS) {
                        TradeGuiAutomation.closeTrade()
                        coinsEntered = false
                        firstMismatchAtMs = 0L
                        mismatchHintSent = false
                        tradeSendAttempts++
                        if (tradeSendAttempts >= MAX_TRADE_SEND_ATTEMPTS) {
                            failCompletion(active, "Wrong item too many times — moving on")
                            return
                        }
                        enterStep(Step.SEND_TRADE, "Wrong item — waiting for correct trade…")
                    }
                    return
                }
                firstMismatchAtMs = 0L
                mismatchHintSent = false
                enterStep(Step.ENTER_COINS, "Items OK — entering coins…")
            }
            Step.ENTER_COINS -> {
                if (!TradeGuiAutomation.isTradeOpen()) {
                    enterStep(Step.SEND_TRADE, "Trade closed — resending /trade…")
                    ClientActions.sendTradeRequest(active.playerName)
                    return
                }
                val pay = active.agreedPrice ?: active.bundle?.totalMaxOffer ?: return
                if (!coinsEntered) {
                    if (TradeGuiAutomation.enterCoinAmount(pay)) {
                        coinsEntered = true
                        statusMsg = if (cfg.isTestTradeMode()) {
                            "Test: entered ${CoinFormat.formatTradeEntry(pay)} — verifying…"
                        } else {
                            "Entered ${CoinFormat.formatTradeEntry(pay)} — waiting…"
                        }
                        if (!cfg.isTestTradeMode() && cfg.autoAcceptTrade) {
                            enterStep(Step.WAIT_ACCEPT, statusMsg ?: "Coins entered…")
                        } else if (!cfg.isTestTradeMode()) {
                            statusMsg = "Coins set — accept manually or §f/drift lowball accept true"
                        }
                    } else if (now - stepEnteredMs > 5_000L) {
                        statusMsg = "Could not open coin entry — retrying…"
                        stepEnteredMs = now
                    }
                    return
                }
                if (cfg.isTestTradeMode()) {
                    val offered = TradeGuiAutomation.currentYourCoinOffer()
                    if (offered >= pay * 0.85) {
                        enterStep(
                            Step.TEST_VERIFY_COINS,
                            "Test: coins OK (${CoinFormat.formatPlain(offered)}) — cancelling…",
                        )
                    } else if (now - stepEnteredMs > 8_000L) {
                        statusMsg = "Test: coins not verified (have ${CoinFormat.formatPlain(offered)}, need ${CoinFormat.formatPlain(pay)})"
                        coinsEntered = false
                        stepEnteredMs = now
                    } else {
                        statusMsg = "Test: verifying coin entry…"
                    }
                    return
                }
                if (!cfg.autoAcceptTrade) {
                    statusMsg = "Coins entered — §f/drift lowball accept true§7 to auto-accept"
                    return
                }
                enterStep(Step.WAIT_ACCEPT, "Coins entered — accepting in ${cfg.acceptDelayAfterCoinsMs / 1000}s…")
            }
            Step.TEST_VERIFY_COINS -> {
                if (!TradeGuiAutomation.isTradeOpen()) {
                    completeTestRun(active, "Trade closed before test cancel")
                    return
                }
                if (now - stepEnteredMs >= 2_000L) {
                    enterStep(Step.TEST_CANCEL, "Test: closing trade…")
                }
            }
            Step.TEST_CANCEL -> {
                if (TradeGuiAutomation.isTradeOpen()) {
                    TradeGuiAutomation.closeTrade()
                }
                completeTestRun(active, null)
            }
            Step.WAIT_ACCEPT -> {
                if (!TradeGuiAutomation.isTradeOpen()) {
                    enterStep(Step.SEND_TRADE, "Trade closed — resending /trade…")
                    ClientActions.sendTradeRequest(active.playerName)
                    return
                }
                if (!cfg.autoAcceptTrade) {
                    statusMsg = "Coins entered — §f/drift lowball accept true§7 to auto-accept"
                    return
                }
                if (now - stepEnteredMs >= cfg.acceptDelayAfterCoinsMs) {
                    enterStep(Step.ACCEPT, "Clicking accept…")
                } else {
                    val left = ((cfg.acceptDelayAfterCoinsMs - (now - stepEnteredMs)) / 1000L).coerceAtLeast(0L)
                    statusMsg = "Accepting in ${left}s…"
                }
            }
            Step.ACCEPT -> {
                if (!TradeGuiAutomation.isTradeOpen()) return
                if (cfg.autoAcceptTrade) {
                    TradeGuiAutomation.clickAcceptSlot()
                    statusMsg = "Accept clicked — waiting for confirm…"
                }
            }
        }
    }

    fun onPartnerLeft(active: IslandTradeSession) {
        if (session?.sessionId != active.sessionId) return
        failCompletion(active, "${active.playerName} left — moving on")
    }

    private fun failCompletion(active: IslandTradeSession, reason: String) {
        log.warn("Trade completion failed: {}", reason)
        statusMsg = reason
        reset()
        IslandTradeSessionManager.onCompletionFailed(active.playerName, reason)
    }

    fun onTradeCompleted(playerName: String) {
        val active = session ?: return
        if (!active.playerName.equals(playerName, ignoreCase = true)) return
        if (ConfigManager.config.islandLowball.isTestTradeMode()) {
            log.warn("Trade completed during test mode — ignoring purchase log")
            reset()
            Minecraft.getInstance().execute { LowballStartLoop.stop() }
            return
        }
        val bundle = active.bundle ?: return
        val agreed = active.agreedPrice ?: bundle.totalMaxOffer
        val splits = BundleOfferCalculator.splitPaidByAnchor(agreed, bundle.items)
        for ((item, paid) in bundle.items.zip(splits)) {
            TradeAutomationDatabase.recordIslandPurchase(
                playerName = active.playerName,
                displayName = item.details.displayName,
                internalId = item.details.internalId,
                fingerprint = item.fingerprint,
                paidPrice = paid,
                fairValue = item.anchorPrice,
                firstOffer = item.firstOffer,
                maxOffer = item.maxOffer,
                recommendedSell = item.anchorPrice * 1.05,
                listedPrice = null,
                attributesJson = item.details.attributesJson(),
            )
        }
        active.phase = IslandSessionPhase.DONE
        postTradeSummaryChat(
            itemLabel = bundle.itemLabel,
            playerName = active.playerName,
            paid = agreed,
            anchor = bundle.totalAnchor,
            firstOffer = bundle.totalFirstOffer,
            maxOffer = bundle.totalMaxOffer,
        )
        log.info("Completed purchase from {} for {}", active.playerName, agreed)
        reset()
        IslandTradeSessionManager.finishActiveAndPromote()
    }

    private fun enterStep(next: Step, msg: String) {
        step = next
        stepEnteredMs = System.currentTimeMillis()
        statusMsg = msg
    }

    private fun completeTestRun(active: IslandTradeSession, note: String?) {
        val bundle = active.bundle
        val agreed = active.agreedPrice ?: bundle?.totalMaxOffer ?: 0.0
        val coinsInTrade = TradeGuiAutomation.currentYourCoinOffer()
        if (bundle != null) {
            postTestSummaryChat(
                itemLabel = bundle.itemLabel,
                playerName = active.playerName,
                agreed = agreed,
                coinsEntered = coinsInTrade,
                anchor = bundle.totalAnchor,
                firstOffer = bundle.totalFirstOffer,
                maxOffer = bundle.totalMaxOffer,
                note = note,
            )
        } else if (note != null) {
            val player = Minecraft.getInstance().player ?: return
            player.displayClientMessage(Component.literal("§eDrift test §7— $note"), false)
        }
        log.info(
            "Test run complete for {} — agreed {} coins in trade {}",
            active.playerName,
            agreed,
            coinsInTrade,
        )
        reset()
        Minecraft.getInstance().execute { LowballStartLoop.stop() }
    }

    fun postTradeSummaryChat(
        itemLabel: String,
        playerName: String,
        paid: Double,
        anchor: Double,
        firstOffer: Double,
        maxOffer: Double,
    ) {
        val player = Minecraft.getInstance().player ?: return
        player.displayClientMessage(
            Component.literal(
                "§aDrift §7bought §f$itemLabel §7from §f$playerName §7for §6${CoinFormat.formatPlain(paid)}",
            ),
            false,
        )
        player.displayClientMessage(
            Component.literal(
                "§7Anchor §6${CoinFormat.formatPlain(anchor)} §8| " +
                    "§aFirst §a${CoinFormat.formatPlain(firstOffer)} §8| " +
                    "§eMax §e${CoinFormat.formatPlain(maxOffer)}",
            ),
            false,
        )
    }

    private fun postTestSummaryChat(
        itemLabel: String,
        playerName: String,
        agreed: Double,
        coinsEntered: Double,
        anchor: Double,
        firstOffer: Double,
        maxOffer: Double,
        note: String?,
    ) {
        val player = Minecraft.getInstance().player ?: return
        player.displayClientMessage(
            Component.literal(
                "§eDrift TEST §7— §f$itemLabel §7with §f$playerName §7@ §6${CoinFormat.formatPlain(agreed)} " +
                    "§8(coins in trade: §6${CoinFormat.formatPlain(coinsEntered)}§8)",
            ),
            false,
        )
        player.displayClientMessage(
            Component.literal(
                "§7Anchor §6${CoinFormat.formatPlain(anchor)} §8| " +
                    "§aFirst §a${CoinFormat.formatPlain(firstOffer)} §8| " +
                    "§eMax §e${CoinFormat.formatPlain(maxOffer)} §8| §7no purchase logged",
            ),
            false,
        )
        note?.let {
            player.displayClientMessage(Component.literal("§8$it"), false)
        }
        player.displayClientMessage(
            Component.literal("§7Lowball stopped. §f/drift lowball mode live§7 + §faccept true§7 for real buys."),
            false,
        )
    }
}
