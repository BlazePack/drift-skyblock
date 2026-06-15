package dev.drift.automation

import dev.drift.core.ModConstants
import dev.drift.data.pricing.ItemAnalyzer
import dev.drift.inventory.InventoryUtils
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import org.slf4j.LoggerFactory

/**
 * Hub Selector chest menu — "Hub 1" is one right and one down from the top-left (grid [1,1]).
 */
object HubMenuAutomation {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-hub-menu")

    /** Grid column/row (0-based): one right, one down from top-left. */
    const val HUB_ONE_COLUMN = 1
    const val HUB_ONE_ROW = 1
    const val HUB_TWO_COLUMN = 2
    const val HUB_TWO_ROW = 1
    const val MENU_COLUMNS = 9

    const val HUB_ONE_LABEL = "Hub 1"
    const val HUB_TWO_LABEL = "Hub 2"

    fun isChestMenuOpen(): Boolean =
        Minecraft.getInstance().screen is AbstractContainerScreen<*>

    fun clickHubOne(): Boolean = clickHub(1)

    fun clickHubTwo(): Boolean = clickHub(2)

    /**
     * Left-clicks Hub 1 or Hub 2 in the open chest menu.
     * Hub 1 = grid [1,1]; Hub 2 = one column right [2,1].
     */
    fun clickHub(hubNumber: Int): Boolean {
        if (!isChestMenuOpen()) {
            log.warn("Cannot click Hub {} — no container screen open", hubNumber)
            return false
        }

        val menuSlot = findHubMenuSlot(hubNumber)
        if (menuSlot == null) {
            log.warn("Hub {} slot not found", hubNumber)
            return false
        }

        InventoryUtils.clickSlot(menuSlot)
        log.info("Clicked Hub {} (menu slot {})", hubNumber, menuSlot)
        return true
    }

    private fun findHubMenuSlot(hubNumber: Int): Int? {
        val label = when (hubNumber) {
            1 -> HUB_ONE_LABEL
            2 -> HUB_TWO_LABEL
            else -> "Hub $hubNumber"
        }
        findMenuSlotByItemName(label)?.let { return it }
        val col = when (hubNumber) {
            1 -> HUB_ONE_COLUMN
            2 -> HUB_TWO_COLUMN
            else -> hubNumber.coerceAtLeast(1)
        }
        return menuSlotAtGrid(col, HUB_ONE_ROW, MENU_COLUMNS)
    }

    private fun findMenuSlotByItemName(substring: String): Int? {
        for (slot in InventoryUtils.getItemsInOpenChestWithNull()) {
            if (slot.item.isEmpty) continue
            val name = ItemAnalyzer.stripColor(slot.item.hoverName.string)
            if (name.contains(substring, ignoreCase = true)) {
                return slot.index
            }
        }
        return null
    }

    /** Menu slot index for chest grid position (9-wide rows, vanilla chest layout). */
    fun menuSlotAtGrid(col: Int, row: Int, columns: Int = MENU_COLUMNS): Int? {
        val containerIndex = row * columns + col
        for (slot in InventoryUtils.getItemsInOpenChestWithNull()) {
            if (slot.containerSlot == containerIndex) {
                return slot.index
            }
        }
        return null
    }
}
