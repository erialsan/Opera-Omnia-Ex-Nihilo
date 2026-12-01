package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import thaumcraft.api.ThaumcraftApi
import thaumcraft.api.aspects.Aspect
import thaumcraft.api.aspects.AspectList

internal fun registerThaumcraftTreeRecipes(resources: Item) {
    val plants = GameRegistry.findItem("Thaumcraft", "blockCustomPlant") ?: return
    val greatwood = ItemStack(plants, 1, 0)
    ThaumcraftApi.addInfusionCraftingRecipe(
        "INFUSION",
        ItemStack(plants, 1, 1),
        6,
        AspectList().add(Aspect.TREE, 48).add(Aspect.MAGIC, 24).add(Aspect.ORDER, 24),
        greatwood,
        arrayOf(
            ItemStack(resources, 1, 14),
            ItemStack(Items.diamond),
            ItemStack(resources, 1, 14),
            ItemStack(Items.diamond),
        ),
    )
}
