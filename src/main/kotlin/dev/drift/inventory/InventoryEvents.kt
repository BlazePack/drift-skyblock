package dev.drift.inventory

class InventoryFullyOpenedEvent(private val inventory: OtherInventoryData.Inventory) {
    val inventoryName: String get() = inventory.title
}

class InventoryCloseEvent(val inventoryTitle: String, val reopenSameName: Boolean)
