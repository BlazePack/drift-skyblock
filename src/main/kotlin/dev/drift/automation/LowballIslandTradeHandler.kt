package dev.drift.automation

import dev.drift.compat.displayClientMessage
import dev.drift.core.ModConstants
import dev.drift.data.pricing.AnchorPriceService
import dev.drift.data.pricing.LowballExcludeList
import dev.drift.data.pricing.DynamicOfferCalculator
import dev.drift.data.pricing.ItemAnalyzer
import dev.drift.data.pricing.PetLevelNormalizer
import dev.drift.data.pricing.SessionPricedItem
import dev.drift.data.pricing.SkyBlockNbtReader
import dev.drift.data.pricing.IslandSessionLogDatabase
import dev.drift.data.pricing.StoredMarketComp
import dev.drift.data.pricing.TradeAutomationDatabase
import dev.drift.data.pricing.TradeItemAttributes
import dev.drift.data.pricing.TradeItemCategory
import dev.drift.features.trading.LowballTradePanelState
import dev.drift.features.trading.TradeSessionFeature
import dev.drift.util.CoinFormat
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import org.slf4j.LoggerFactory

/**
 * `/drift lowball start` island phase: player-linked trades, bundle pricing, negotiator queue.
 */
object LowballIslandTradeHandler {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-island-trade")

    private enum class Step {
        IDLE,
        WAIT_TRADE,
        LOG_ITEM,
    }

    private var step = Step.IDLE
    private var islandSessionStarted = false
    private var tradesLogged = 0
    private var scheduledCloseAtMs = 0L
    private var currentTradeSession: IslandTradeSession? = null

    fun reset() {
        if (islandSessionStarted) {
            IslandSessionLogDatabase.endIslandBlock("handler_reset")
        }
        step = Step.IDLE
        islandSessionStarted = false
        tradesLogged = 0
        scheduledCloseAtMs = 0L
        currentTradeSession = null
        IslandTradeSessionManager.reset()
        LowballTradePanelState.clear()
    }

    /** Player left private island — stop island trade intake without ending the hub/lowball loop. */
    fun onLeftIsland() {
        if (!islandSessionStarted) return
        islandSessionStarted = false
        step = Step.IDLE
        scheduledCloseAtMs = 0L
        currentTradeSession = null
        IslandTradeSessionManager.reset()
        IslandNegotiationChat.endSession()
        LowballTradePanelState.clear()
        log.info("Left island — island trade handler idle")
    }

    fun onArrivedOnIsland() {
        if (islandSessionStarted) return
        islandSessionStarted = true
        TradeAutomationDatabase.init()
        IslandSessionLogDatabase.init()
        IslandSessionLogDatabase.beginIslandBlock(IslandVisitorTracker.visitorCount())
        IslandTradeSessionManager.reset()
        step = Step.WAIT_TRADE
        tradesLogged = 0
        log.info("Island trade session active — pendingTradeFrom-only accept")
    }

    fun tick(): String? {
        if (!islandSessionStarted) return null
        val negotiateStatus = IslandTradeSessionManager.tickNegotiation()
        return when (step) {
            Step.IDLE -> negotiateStatus
            Step.WAIT_TRADE -> tickWaitTrade() ?: negotiateStatus
            Step.LOG_ITEM -> tickLogItem() ?: negotiateStatus
        }
    }

    fun shouldAutoAcceptTradeFrom(playerName: String): Boolean =
        islandSessionStarted && IslandTradeSessionManager.shouldAutoAcceptTradeFrom(playerName)

    fun onTradeOpened() {
        if (!islandSessionStarted) return
        IslandTradeRequestNudge.onTradeOpened()
        val partner = IslandTradeSessionManager.consumePendingPartner()
            ?: IslandTradeSessionManager.activePlayerName()
            ?: return
        if (!IslandTradeSessionManager.shouldProcessTradeFrom(partner)) {
            scheduledCloseAtMs = System.currentTimeMillis() + 200L
            log.info("Ignoring trade from {} — active completion with another player", partner)
            return
        }
        val session = IslandTradeSessionManager.onTradeOpened(partner)
        currentTradeSession = session
        IslandSessionLogDatabase.event(
            "trade_open",
            partner,
            mapOf("session_id" to session.sessionId, "phase" to session.phase.name),
        )
        scheduledCloseAtMs = 0L
        if (session.phase == IslandSessionPhase.COMPLETING) {
            step = Step.LOG_ITEM
            return
        }
        if (session.phase == IslandSessionPhase.NEGOTIATING) {
            scheduledCloseAtMs = System.currentTimeMillis() + 300L
            log.info("Closing preview trade during negotiation with {}", partner)
            step = Step.WAIT_TRADE
            return
        }
        LowballTradePanelState.showWaiting()
        step = Step.LOG_ITEM
    }

    private fun tickWaitTrade(): String? {
        if (TradeGuiAutomation.isTradeOpen()) {
            onTradeOpened()
            return "Trade open — reading items"
        }
        return "Waiting for trade… ($tradesLogged logged)"
    }

    private fun tickLogItem(): String? {
        if (runScheduledTradeClose()) {
            return "Closing trade…"
        }

        if (!TradeGuiAutomation.isTradeOpen()) {
            scheduledCloseAtMs = 0L
            val session = currentTradeSession
            currentTradeSession = null
            if (session != null) {
                if (session.bundle != null &&
                    session.phase !in setOf(
                        IslandSessionPhase.COMPLETING,
                        IslandSessionPhase.NEGOTIATING,
                        IslandSessionPhase.AGREED,
                    )
                ) {
                    IslandTradeSessionManager.schedulePostCloseNegotiate(session)
                } else if (session.pricingPending > 0 && session.bundle == null) {
                    IslandTradeSessionManager.armPricingHold(session)
                }
            }
            step = Step.WAIT_TRADE
            LowballTradePanelState.clear()
            return if (session?.phase == IslandSessionPhase.QUEUED) {
                "Queued ${session.playerName} — finishing active visitor first"
            } else {
                "Trade closed — waiting for next ($tradesLogged logged)"
            }
        }

        val session = currentTradeSession ?: run {
            step = Step.WAIT_TRADE
            return "Trade session lost — waiting"
        }

        if (session.phase == IslandSessionPhase.COMPLETING) {
            val partner = TradeSessionFeature.tradePartnerName()
            if (partner != null && !partner.equals(session.playerName, ignoreCase = true)) {
                if (scheduledCloseAtMs == 0L) {
                    scheduledCloseAtMs = System.currentTimeMillis() + 300L
                }
                return "Wrong player ($partner) — closing…"
            }
            return IslandTradeCompletion.statusMessage()
                ?: "Completing trade with ${session.playerName}…"
        }

        if (session.phase == IslandSessionPhase.NEGOTIATING) {
            if (TradeGuiAutomation.isTradeOpen()) {
                if (scheduledCloseAtMs == 0L) {
                    scheduledCloseAtMs = System.currentTimeMillis() + 300L
                }
                return "Negotiating — closing preview trade…"
            }
            return IslandTradeSessionManager.tickNegotiation()
                ?: "Negotiating with ${session.playerName}…"
        }

        if (session.phase == IslandSessionPhase.QUEUED) {
            return "Queued ${session.playerName} — logging their item(s)…"
        }

        if (session.phase == IslandSessionPhase.DECLINED) {
            if (scheduledCloseAtMs == 0L) {
                scheduledCloseAtMs = System.currentTimeMillis() + 400L
            }
            return "Declined — closing trade…"
        }

        val stacks = TradeOtherItemPicker.pickAllOtherPlayerItems()
        if (stacks.isEmpty()) {
            LowballTradePanelState.showWaiting()
            return "Waiting for item in trade…"
        }

        val names = stacks.map { TradeOtherItemPicker.displayName(it) }
        LowballTradePanelState.showItems(names)

        if (TradeItemIntake.allStacksAreReshows(session, stacks)) {
            if (scheduledCloseAtMs == 0L) {
                scheduledCloseAtMs = System.currentTimeMillis() + 600L
            }
            return "Same item(s) as before — closing preview trade…"
        }

        var newlySaved = 0
        for (stack in stacks) {
            val details = TradeItemAttributes.build(stack)
            val fingerprint = TradeItemFingerprint.of(stack, details)
            when (TradeItemIntake.decide(session, details, fingerprint)) {
                TradeItemIntake.Decision.ReshowExact -> continue
                TradeItemIntake.Decision.WrongItemType -> {
                    if (scheduledCloseAtMs == 0L) {
                        scheduledCloseAtMs = System.currentTimeMillis() + 400L
                    }
                    val msg = TradeItemIntake.wrongItemMessage(session, details)
                    Minecraft.getInstance().player?.displayClientMessage(
                        Component.literal("§cDrift §7$msg"),
                        false,
                    )
                    log.warn("Trade item type mismatch for {}: {}", session.playerName, msg)
                    return msg
                }
                TradeItemIntake.Decision.NewItem -> {}
            }
            if (!session.markIntakeFingerprint(fingerprint)) continue

            IslandTradeSessionManager.onItemPricingStarted(session)
            val rowId = TradeAutomationDatabase.logVisitorOffer(
                details = details,
                playerName = session.playerName,
                sessionId = session.sessionId,
            )
            tradesLogged++
            newlySaved++
            if (IslandTradeSessionManager.shouldNotifyItemSaved(session, fingerprint)) {
                notifyItemSaved(details)
                maybeAnnouncePetLevelNormalization(session, stack, details)
            }
            if (LowballExcludeList.matchesItemName(details.displayName)) {
                IslandTradeSessionManager.onItemExcluded(session, details)
                continue
            }
            AnchorPriceService.request(
                stack,
                details,
                onResult = { result ->
                val anchor = CoinFormat.roundTradePrice(result.anchorPrice)
                val offers = DynamicOfferCalculator.compute(
                    anchorPrice = anchor,
                    sellTimeMs = result.anchorMatch?.timeToSellMs,
                )
                val first = offers.firstOffer
                val max = offers.maxOffer
                if (rowId != null) {
                    TradeAutomationDatabase.updateVisitorOfferPricing(
                        rowId = rowId,
                        price = anchor,
                        firstOffer = first,
                        maxOffer = max,
                        marketComps = result.matches.map { comp ->
                            StoredMarketComp(
                                source = comp.source,
                                price = comp.price,
                                sellerName = comp.sellerName,
                                matchPercent = comp.attributeMatchPercent,
                            )
                        },
                    )
                    IslandSessionLogDatabase.event(
                        "item_priced",
                        session.playerName,
                        mapOf(
                            "item" to details.displayName,
                            "anchor" to anchor,
                            "first_offer" to first,
                            "max_offer" to max,
                            "comps" to result.matches.size,
                        ),
                    )
                }
                val row = SessionPricedItem(
                    details = details,
                    fingerprint = fingerprint,
                    dbRowId = rowId,
                    anchorPrice = anchor,
                    firstOffer = first,
                    maxOffer = max,
                    sellTimeMs = result.anchorMatch?.timeToSellMs,
                    firstOfferPercent = offers.firstOfferPercent,
                    maxOfferPercent = offers.maxOfferPercent,
                    marketEvidence = result.marketEvidence,
                )
                IslandTradeSessionManager.onItemPriced(session, row)
                val bundle = session.bundle
                if (bundle != null && session.phase != IslandSessionPhase.QUEUED) {
                    LowballTradePanelState.current = LowballTradePanelState.current?.copy(
                        firstOffer = CoinFormat.formatPlain(bundle.totalFirstOffer),
                        maxOffer = CoinFormat.formatPlain(bundle.totalMaxOffer),
                        sellPrice = CoinFormat.formatPlain(bundle.totalAnchor),
                        offerDetail = bundle.describe(),
                    )
                    Minecraft.getInstance().player?.displayClientMessage(
                        Component.literal(
                            "§9Drift §7bundle §a${CoinFormat.formatPlain(bundle.totalFirstOffer)} " +
                                "§7– §e${CoinFormat.formatPlain(bundle.totalMaxOffer)} " +
                                "§8(${bundle.items.size} items)",
                        ),
                        false,
                    )
                } else {
                    LowballTradePanelState.current = LowballTradePanelState.current?.copy(
                        firstOffer = CoinFormat.formatPlain(first),
                        maxOffer = CoinFormat.formatPlain(max),
                        sellPrice = CoinFormat.formatPlain(anchor),
                        offerDetail = DynamicOfferCalculator.describe(offers),
                    )
                }
                },
                onFailed = { reason ->
                    IslandTradeSessionManager.onItemPricingFailed(session, reason)
                },
            )
        }

        if (newlySaved > 0) {
            val count = (session.items.size + newlySaved).coerceAtLeast(1)
            val openMs = LowballTradeTiming.tradeOpenMs(count)
            scheduledCloseAtMs = System.currentTimeMillis() + openMs
        }

        return when {
            newlySaved > 0 -> {
                val sec = LowballTradeTiming.tradeOpenMs(session.items.size) / 1000L
                "Saved $newlySaved item(s) — closing in ${sec}s"
            }
            scheduledCloseAtMs > 0L -> {
                val sec = ((scheduledCloseAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                "Closing trade in ${sec}s…"
            }
            else -> "Waiting for item in trade…"
        }
    }

    fun tradesLoggedCount(): Int = tradesLogged

    fun requestCloseTradeSoon(sessionId: String) {
        val session = currentTradeSession ?: return
        if (session.sessionId != sessionId) return
        scheduledCloseAtMs = System.currentTimeMillis() + 500L
    }

    private fun runScheduledTradeClose(): Boolean {
        if (scheduledCloseAtMs == 0L) return false
        if (System.currentTimeMillis() < scheduledCloseAtMs) return false
        scheduledCloseAtMs = 0L
        if (TradeGuiAutomation.isTradeOpen()) {
            TradeGuiAutomation.closeTrade()
            log.info("Auto-closed trade after item save")
        }
        return true
    }

    private fun notifyItemSaved(details: TradeItemAttributes.ItemDetails) {
        Minecraft.getInstance().player?.displayClientMessage(
            Component.literal(
                "§aDrift §7saved §f${details.displayName} §8(${details.rows.size} attributes)",
            ),
            false,
        )
    }

    private fun maybeAnnouncePetLevelNormalization(
        session: IslandTradeSession,
        stack: net.minecraft.world.item.ItemStack,
        details: TradeItemAttributes.ItemDetails,
    ) {
        if (details.category != TradeItemCategory.PET) return
        val actualLevel = details.rows
            .find { it.label.equals("actual level", ignoreCase = true) }
            ?.value
            ?.toIntOrNull() ?: return

        val extra = SkyBlockNbtReader.extraAttributes(stack) ?: return
        val analyzed = ItemAnalyzer.analyze(stack)
        val golden = PetLevelNormalizer.isGoldenDragon(
            analyzed.internalId,
            PetLevelNormalizer.petType(extra, analyzed.internalId),
            analyzed.cleanName,
        )
        val result = PetLevelNormalizer.normalize(golden, actualLevel)
        val notice = PetLevelNormalizer.visitorNotice(
            result,
            golden,
            PetLevelNormalizer.petLabel(analyzed.cleanName),
        ) ?: return
        ClientActions.sendChat(PlayerFacingChat.publicLine(notice))
        IslandSessionLogDatabase.event(
            "pet_level_normalized",
            session.playerName,
            mapOf(
                "item" to details.displayName,
                "actual" to result.actualLevel,
                "pricing" to result.pricingLevel,
                "golden_dragon" to golden,
            ),
        )
    }
}
