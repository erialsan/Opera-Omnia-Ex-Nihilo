package ooen.cribrum

import net.minecraft.inventory.InventoryCrafting
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.oredict.ShapedOreRecipe

private const val CRAFTING_GRID_CENTER_SLOT = 4

internal class MeshUpgradeRecipe(
    output: ItemStack,
    material: ItemStack,
    previous: ItemStack,
) : ShapedOreRecipe(output, " M ", "MPM", " M ", 'M', material, 'P', previous) {
    override fun getCraftingResult(inventory: InventoryCrafting): ItemStack =
        super.getCraftingResult(inventory).also {
            it.tagCompound =
                inventory.getStackInSlot(CRAFTING_GRID_CENTER_SLOT)?.tagCompound?.copy()
                    as? NBTTagCompound
        }
}
