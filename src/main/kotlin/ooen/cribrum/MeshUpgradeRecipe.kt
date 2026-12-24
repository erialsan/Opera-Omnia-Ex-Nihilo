package ooen.cribrum

import net.minecraft.inventory.InventoryCrafting
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.oredict.ShapedOreRecipe

internal class MeshUpgradeRecipe(
    output: ItemStack,
    material: Any,
    previous: ItemStack,
) : ShapedOreRecipe(output, " M ", "MPM", " M ", 'M', material, 'P', previous) {
    override fun getCraftingResult(inventory: InventoryCrafting): ItemStack =
        super.getCraftingResult(inventory).also { result ->
            val source =
                (0..<inventory.sizeInventory).firstNotNullOfOrNull { slot ->
                    inventory.getStackInSlot(slot)?.takeIf { it.item is StringMesh }
                }
            result.tagCompound = source?.tagCompound?.copy() as? NBTTagCompound
        }
}
