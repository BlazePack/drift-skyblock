package dev.drift.automation

import dev.drift.data.pricing.TradeItemAttributes
import net.minecraft.world.item.ItemStack

/** Decide whether a trade slot should be logged again or treated as a re-show of a priced item. */
object TradeItemIntake {
    enum class Decision {
        /** Same item type and same attributes as something we already logged — preview only. */
        ReshowExact,
        /** New item (or same type with different attributes) — log and price. */
        NewItem,
        /**
         * Different SkyBlock item than what we already priced for this visitor
         * (e.g. Hyperion → Livid Dagger swap) — do not log; close trade.
         */
        WrongItemType,
    }

    fun decide(
        session: IslandTradeSession,
        stack: ItemStack,
        details: TradeItemAttributes.ItemDetails,
    ): Decision {
        val fingerprint = TradeItemFingerprint.of(stack, details)
        return decide(session, details, fingerprint)
    }

    fun decide(
        session: IslandTradeSession,
        details: TradeItemAttributes.ItemDetails,
        fingerprint: String,
    ): Decision {
        if (session.items.isEmpty() && session.intakeFingerprints.isEmpty()) {
            return Decision.NewItem
        }

        val pricedOfType = session.items.filter { TradeItemFingerprint.sameItemType(it.details, details) }
        if (pricedOfType.isNotEmpty()) {
            if (pricedOfType.any { TradeItemFingerprint.sameExact(it.fingerprint, fingerprint, it.details, details) }) {
                return Decision.ReshowExact
            }
            return Decision.NewItem
        }

        if (session.items.isNotEmpty()) {
            return Decision.WrongItemType
        }

        if (fingerprint in session.intakeFingerprints) {
            return Decision.ReshowExact
        }
        if (session.intakeFingerprints.any { stored ->
                TradeItemFingerprint.sameExact(stored, fingerprint, null, details)
            }
        ) {
            return Decision.ReshowExact
        }

        return Decision.NewItem
    }

    fun allStacksAreReshows(session: IslandTradeSession, stacks: List<ItemStack>): Boolean {
        if (stacks.isEmpty()) return false
        return stacks.all { stack ->
            val details = TradeItemAttributes.build(stack)
            decide(session, stack, details) == Decision.ReshowExact
        }
    }

    fun expectedItemLabel(session: IslandTradeSession): String? =
        session.bundle?.itemLabel
            ?: session.items.firstOrNull()?.details?.displayName

    fun wrongItemMessage(session: IslandTradeSession, actual: TradeItemAttributes.ItemDetails): String {
        val need = expectedItemLabel(session) ?: "the item we priced"
        return "wrong item — need $need, not ${actual.displayName}"
    }
}
