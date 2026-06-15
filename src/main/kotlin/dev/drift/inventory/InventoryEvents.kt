package dev.drift.inventory

import net.minecraft.world.item.ItemStack

sealed class InventoryOpenEvent(private val inventory: OtherInventoryData.Inventory) {
    val inventoryId: Int get() = inventory.windowId
    val inventoryName: String get() = inventory.title
    val inventorySize: Int get() = inventory.slotCount
    val inventoryItems: Map<Int, ItemStack> get() = inventory.items.filterValues { !it.isEmpty }
    val fullyOpenedOnce: Boolean get() = inventory.fullyOpenedOnce
}

class InventoryFullyOpenedEvent(inventory: OtherInventoryData.Inventory) : InventoryOpenEvent(inventory)

class InventoryUpdatedEvent(inventory: OtherInventoryData.Inventory) : InventoryOpenEvent(inventory)

class InventoryCloseEvent(val inventoryTitle: String, val reopenSameName: Boolean)
