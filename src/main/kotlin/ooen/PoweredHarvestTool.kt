package ooen

import net.minecraft.item.ItemStack

internal interface PoweredHarvestTool {
    fun consumeHarvestEnergy(stack: ItemStack): Boolean
}
