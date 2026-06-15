package dev.drift.features.trading

import dev.drift.automation.TradeOtherItemPicker
import dev.drift.data.pricing.ItemAnalyzer
import dev.drift.inventory.InventoryDetector
import dev.drift.inventory.InventoryUtils
import dev.drift.inventory.OtherInventoryData
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.world.item.ItemStack

/** Tracks open player trade GUI and reads slot items. */
object TradeSessionFeature {
    private val otherList = TradeOtherItemPicker.otherSlotIndices

    private val yourList = (0..3).flatMap { x ->
        (0..3).map { y -> x + 9 * y }
    }.toSet()

    val inventory: InventoryDetector = InventoryDetector(
        onOpenInventory = { onOpen() },
        checkInventoryName = { name -> isTradeInventoryTitle(name) },
    ).also { InventoryDetector.register(it) }

    private fun isTradeInventoryTitle(name: String): Boolean {
        val plain = ItemAnalyzer.stripColor(name).trim()
        if (!plain.startsWith("You", ignoreCase = true)) return false
        if (plain.contains("Are you sure", ignoreCase = true)) return false
        return plain.length > 3
    }

    var otherItems: Map<Int, ItemStack> = emptyMap()
        private set

    var yourItems: Map<Int, ItemStack> = emptyMap()
        private set

    var lastDebugLines: List<String> = emptyList()
        private set

    private var clientTick = 0

    fun init() {
        ClientTickEvents.END_CLIENT_TICK.register {
            clientTick++
            onTick(clientTick)
        }
    }

    fun isInTrade(): Boolean = inventory.isInside()

    /** Parse other player from trade GUI title, e.g. "You  and PlayerName". */
    fun tradePartnerName(): String? {
        val screen = Minecraft.getInstance().screen ?: return null
        val title = ItemAnalyzer.stripColor(screen.title.string).trim()
        val andIdx = title.indexOf(" and ", ignoreCase = true)
        if (andIdx < 0) return null
        val tail = title.substring(andIdx + 5).trim()
        return tail.takeIf { it.length in 3..16 && it.matches(Regex("[A-Za-z0-9_]+")) }
    }

    fun refreshTradeItems() {
        if (!inventory.isInside()) return
        updateMaps()
    }

    fun firstOtherStack(): ItemStack? = TradeOtherItemPicker.pickOtherPlayerItem()

    private fun onOpen() {
        otherItems = emptyMap()
        yourItems = emptyMap()
    }

    private fun onTick(tick: Int) {
        if (!inventory.isInside()) {
            otherItems = emptyMap()
            yourItems = emptyMap()
            lastDebugLines = emptyList()
            return
        }
        if (tick % 2 != 0) return
        updateMaps()
    }

    private fun updateMaps() {
        val (other, your, debug) = readTradeMaps()
        otherItems = other
        yourItems = your
        lastDebugLines = if (other.isEmpty() && your.isEmpty()) debug else emptyList()
    }

    private fun readTradeMaps(): Triple<Map<Int, ItemStack>, Map<Int, ItemStack>, List<String>> {
        val otherMap = mutableMapOf<Int, ItemStack>()
        val yourMap = mutableMapOf<Int, ItemStack>()
        val debug = mutableListOf<String>()

        fun assign(chestIndex: Int, stack: ItemStack) {
            if (stack.isEmpty) return
            if (chestIndex in otherList) otherMap[chestIndex] = stack
            if (chestIndex in yourList) yourMap[chestIndex] = stack
        }

        val screenSlots = InventoryUtils.getItemsInOpenChestWithNull()
        for (slot in screenSlots) {
            assign(slot.containerSlot, slot.item)
            assign(slot.index, slot.item)
        }

        for ((index, stack) in OtherInventoryData.currentChestSlotItems) {
            assign(index, stack)
        }

        if (otherMap.isEmpty() && yourMap.isEmpty()) {
            val screen = Minecraft.getInstance().screen
            debug += "§7Screen: §8${screen?.javaClass?.simpleName ?: "null"}"
            debug += "§7GUI slots: §f${screenSlots.size} §7packet: §f${OtherInventoryData.currentChestSlotItems.size}"
        }

        return Triple(otherMap, yourMap, debug)
    }
}
