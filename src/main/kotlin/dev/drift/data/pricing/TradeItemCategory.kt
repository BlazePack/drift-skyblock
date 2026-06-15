package dev.drift.data.pricing

/** SkyBlock trade item kinds — drives which NBT fields are extracted. */
enum class TradeItemCategory(val displayName: String) {
    PET("Pet"),
    WEAPON("Weapon"),
    ARMOR("Armor"),
    TOOL("Tool"),
    ACCESSORY("Accessory"),
    CONSUMABLE("Consumable"),
    COIN("Coins"),
    MATERIAL("Material"),
    MISC("Item"),
}
