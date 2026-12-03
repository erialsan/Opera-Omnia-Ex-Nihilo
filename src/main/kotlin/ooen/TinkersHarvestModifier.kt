package ooen

import net.minecraft.item.ItemStack

internal enum class TinkersHarvestModifier(val tag: String) {
    CROOKING("OoenCrooking"),
    SMASHING("OoenSmashing");

    fun isOn(tool: ItemStack): Boolean =
        tool.tagCompound?.getCompoundTag("InfiTool")?.getBoolean(tag) == true
}
