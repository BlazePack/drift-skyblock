package dev.drift.inventory

import dev.drift.util.plainText
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket
import net.minecraft.world.inventory.MenuType
import net.minecraft.world.item.ItemStack
import org.slf4j.LoggerFactory

/** Rebuilds open chest contents from packets for trade / menu automation. */
object OtherInventoryData {
    private val log = LoggerFactory.getLogger("drift-inventory")

    private var currentInventory: Inventory? = null
    private var acceptItems = false
    private var lateEvent: InventoryUpdatedEvent? = null

    val currentInventoryName: String
        get() = currentInventory?.title.orEmpty()

    val currentWindowId: Int?
        get() = currentInventory?.windowId

    val currentChestSlotItems: Map<Int, ItemStack>
        get() = currentInventory?.items?.filterValues { stack -> !stack.isEmpty } ?: emptyMap()

    private val slotCountMap = mapOf(
        MenuType.ANVIL to 3,
        MenuType.BEACON to 1,
        MenuType.BLAST_FURNACE to 3,
        MenuType.BREWING_STAND to 5,
        MenuType.CARTOGRAPHY_TABLE to 2,
        MenuType.CRAFTING to 9,
        MenuType.CRAFTER_3x3 to 9,
        MenuType.ENCHANTMENT to 2,
        MenuType.FURNACE to 3,
        MenuType.GENERIC_3x3 to 9,
        MenuType.GENERIC_9x1 to 9,
        MenuType.GENERIC_9x2 to 18,
        MenuType.GENERIC_9x3 to 27,
        MenuType.GENERIC_9x4 to 36,
        MenuType.GENERIC_9x5 to 45,
        MenuType.GENERIC_9x6 to 54,
        MenuType.GRINDSTONE to 3,
        MenuType.HOPPER to 5,
        MenuType.LECTERN to 1,
        MenuType.LOOM to 3,
        MenuType.MERCHANT to 3,
        MenuType.SHULKER_BOX to 27,
        MenuType.SMITHING to 3,
        MenuType.SMOKER to 3,
        MenuType.STONECUTTER to 1,
    )

    @JvmStatic
    fun onOpenScreen(packet: ClientboundOpenScreenPacket) {
        val title = packet.title.plainText()
        val windowId = packet.containerId
        val handlerType = packet.type
        val slotCount = slotCountMap[handlerType] ?: run {
            log.warn("Unknown screen handler {} for '{}', assuming 54 slots", handlerType, title)
            54
        }
        close(reopenSameName = title == currentInventory?.title)
        currentInventory = Inventory(windowId, title, slotCount)
        acceptItems = true
    }

    @JvmStatic
    fun onContainerSetSlot(packet: ClientboundContainerSetSlotPacket) {
        if (!acceptItems) {
            currentInventory?.let { inv ->
                if (inv.windowId != packet.containerId) return
                val slot = packet.slot
                if (slot < inv.slotCount) {
                    val itemStack = packet.item
                    if (!itemStack.isEmpty) {
                        inv.items[slot] = itemStack
                        lateEvent = InventoryUpdatedEvent(inv)
                    }
                }
            }
            return
        }
        currentInventory?.let { inv ->
            if (inv.windowId != packet.containerId) return
            val slot = packet.slot
            if (slot < inv.slotCount) {
                val itemStack = packet.item
                if (itemStack.isEmpty) {
                    inv.items.remove(slot)
                } else {
                    inv.items[slot] = itemStack
                }
            } else {
                done(inv)
                return
            }
            if (inv.items.size == inv.slotCount) {
                done(inv)
            }
        }
    }

    @JvmStatic
    fun onContainerClose(@Suppress("UNUSED_PARAMETER") packet: ClientboundContainerClosePacket) {
        close()
    }

    fun onClientCloseContainer(@Suppress("UNUSED_PARAMETER") packet: ServerboundContainerClosePacket) {
        close()
    }

    fun close(title: String = currentInventoryName, reopenSameName: Boolean = false) {
        if (currentInventory != null) {
            InventoryDetector.dispatchClose(InventoryCloseEvent(title, reopenSameName))
        }
        currentInventory = null
        acceptItems = false
        lateEvent = null
    }

    private fun done(inventory: Inventory) {
        val event = InventoryFullyOpenedEvent(inventory)
        InventoryDetector.dispatchFullyOpened(event)
        inventory.fullyOpenedOnce = true
        acceptItems = false
    }

    class Inventory(
        val windowId: Int,
        val title: String,
        val slotCount: Int,
        val items: MutableMap<Int, ItemStack> = mutableMapOf(),
        var fullyOpenedOnce: Boolean = false,
    )
}
