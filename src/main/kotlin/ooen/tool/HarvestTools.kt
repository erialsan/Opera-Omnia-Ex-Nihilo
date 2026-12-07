package ooen.tool

import net.minecraft.item.ItemStack

internal enum class ToolTier(
    val idPrefix: String,
    val material: String?,
) {
    WOOD("wooden", "plankWood"),
    STONE("stone", "cobblestone"),
    IRON("iron", "ingotIron"),
    GOLD("golden", "ingotGold"),
    DIAMOND("diamond", "gemDiamond"),
    EMERALD("emerald", "gemEmerald"),
    NETHERITE("netherite", null),
}

internal interface PoweredHarvestTool {
    fun consumeHarvestEnergy(stack: ItemStack): Boolean
}

internal enum class TinkersHarvestModifier(val tag: String) {
    CROOKING("OoenCrooking"),
    SMASHING("OoenSmashing");

    fun isOn(tool: ItemStack): Boolean =
        tool.tagCompound?.getCompoundTag("InfiTool")?.getBoolean(tag) == true
}
