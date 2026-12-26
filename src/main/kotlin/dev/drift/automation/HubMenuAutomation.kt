package dev.drift.automation

import dev.drift.core.ModConstants
import dev.drift.data.pricing.ItemAnalyzer
import dev.drift.inventory.InventoryUtils
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.component.DataComponents
import org.slf4j.LoggerFactory

/** One hub in the Hub Selector. [players] is null when the menu doesn't show a count. */
data class HubEntry(val slot: Int, val players: Int?, val maxPlayers: Int?, val alreadyHere: Boolean) {
    val isFull: Boolean get() = players != null && maxPlayers != null && players >= maxPlayers
}

/** Hub Selector chest menu: items named "SkyBlock Hub #2" with "Players: 45/80" in the lore. */
object HubMenuAutomation {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-hub-menu")
    private val hubName = Regex("""(?:SkyBlock )?Hub #?(\d+)""", RegexOption.IGNORE_CASE)
    private val playerCount = Regex("""Players:\s*(\d+)\s*/\s*(\d+)""", RegexOption.IGNORE_CASE)

    fun isHubSelectorOpen(): Boolean {
        val screen = Minecraft.getInstance().gui.screen() as? AbstractContainerScreen<*> ?: return false
        return screen.title.string.contains("Hub Selector", ignoreCase = true)
    }

    /** Null while the menu is still filling, or when that hub isn't listed. */
    fun findHub(hubNumber: Int): HubEntry? {
        if (!isHubSelectorOpen()) return null
        for (slot in InventoryUtils.getItemsInOpenChestWithNull()) {
            if (slot.item.isEmpty) continue
            val lore = slot.item.components.get(DataComponents.LORE)?.lines?.map { it.string }.orEmpty()
            return parse(slot.index, slot.item.hoverName.string, lore, hubNumber) ?: continue
        }
        return null
    }

    internal fun parse(slot: Int, name: String, lore: List<String>, hubNumber: Int): HubEntry? {
        val match = hubName.matchEntire(ItemAnalyzer.stripColor(name).trim()) ?: return null
        if (match.groupValues[1].toInt() != hubNumber) return null
        val text = lore.joinToString("\n") { ItemAnalyzer.stripColor(it) }
        val count = playerCount.find(text)
        return HubEntry(
            slot = slot,
            players = count?.groupValues?.get(1)?.toInt(),
            maxPlayers = count?.groupValues?.get(2)?.toInt(),
            alreadyHere = text.contains("already connected", ignoreCase = true),
        )
    }

    fun click(hub: HubEntry) {
        InventoryUtils.clickSlot(hub.slot)
        log.info("Clicked hub in menu slot {}", hub.slot)
    }
}
