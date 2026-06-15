package dev.drift.inventory

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.component.DataComponents
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.ClickType
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack

object InventoryUtils {
    fun openInventoryName(): String = OtherInventoryData.currentInventoryName

    fun openContainerId(): Int? {
        val gui = Minecraft.getInstance().screen as? AbstractContainerScreen<*> ?: return null
        return gui.menu.containerId
    }

    fun packetContainerId(): Int? = OtherInventoryData.currentWindowId

    fun getItemsInOpenChest(): List<Slot> =
        getItemsInOpenChestWithNull().filter { slot -> !slot.item.isEmpty }

    fun getItemsInOpenChestWithNull(): List<Slot> {
        val gui = Minecraft.getInstance().screen as? AbstractContainerScreen<*> ?: return emptyList()
        return gui.menu.slots.filter { slot -> slot.container !is Inventory }
    }

    fun clickSlot(slotId: Int, mouseButton: Int = 0, clickType: ClickType = ClickType.PICKUP) {
        val client = Minecraft.getInstance()
        val player = client.player ?: return
        val gameMode = client.gameMode ?: return
        val windowId = openContainerId() ?: packetContainerId() ?: return
        gameMode.handleInventoryMouseClick(windowId, slotId, mouseButton, clickType, player)
    }

    fun closeOpenScreen() {
        val client = Minecraft.getInstance()
        val player = client.player ?: return
        val containerId = openContainerId() ?: packetContainerId() ?: return
        player.connection.send(
            net.minecraft.network.protocol.game.ServerboundContainerClosePacket(containerId),
        )
        client.setScreen(null)
    }

    fun playerInventorySlots(): List<Slot> {
        val gui = Minecraft.getInstance().screen as? AbstractContainerScreen<*> ?: return emptyList()
        return gui.menu.slots.filter { it.container is Inventory }
    }

    fun findChestSlot(matcher: (ItemStack, List<String>) -> Boolean): Int? {
        for (slot in getItemsInOpenChestWithNull()) {
            val stack = slot.item
            if (stack.isEmpty) continue
            val lore = stack.components.get(DataComponents.LORE)
                ?.lines?.map { it.string } ?: emptyList()
            if (matcher(stack, lore)) return slot.containerSlot
        }
        return null
    }
}
