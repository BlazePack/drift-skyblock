package dev.drift.inventory

class InventoryDetector(
    val onOpenInventory: (InventoryFullyOpenedEvent) -> Unit = {},
    val onCloseInventory: (InventoryCloseEvent) -> Unit = {},
    val checkInventoryName: (String) -> Boolean,
) {
    private var inInventory = false

    fun isInside(): Boolean = inInventory

    internal fun onFullyOpened(event: InventoryFullyOpenedEvent) {
        inInventory = try {
            checkInventoryName(event.inventoryName)
        } catch (_: Exception) {
            false
        }
        if (inInventory) {
            try {
                onOpenInventory(event)
            } catch (_: Exception) {
                // ignore
            }
        }
    }

    internal fun onClose(event: InventoryCloseEvent) {
        inInventory = false
        try {
            onCloseInventory(event)
        } catch (_: Exception) {
            // ignore
        }
    }

    companion object {
        private val detectors = mutableListOf<InventoryDetector>()

        fun register(detector: InventoryDetector) {
            detectors.add(detector)
        }

        internal fun dispatchFullyOpened(event: InventoryFullyOpenedEvent) {
            detectors.forEach { it.onFullyOpened(event) }
        }

        internal fun dispatchClose(event: InventoryCloseEvent) {
            detectors.forEach { it.onClose(event) }
        }
    }
}
