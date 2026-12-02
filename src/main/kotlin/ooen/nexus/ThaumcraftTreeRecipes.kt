package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import thaumcraft.api.ThaumcraftApi
import thaumcraft.api.aspects.Aspect
import thaumcraft.api.aspects.AspectList

private const val SILVERWOOD_INFUSION_INSTABILITY = 6
private const val SILVERWOOD_INFUSION_TREE = 48
private const val SILVERWOOD_INFUSION_MAGIC = 24
private const val SILVERWOOD_INFUSION_ORDER = 24

internal fun registerThaumcraftTreeRecipes(resources: Item) {
    val plants = GameRegistry.findItem("Thaumcraft", "blockCustomPlant") ?: return
    val greatwood = ItemStack(plants, 1, 0)
    ThaumcraftApi.addInfusionCraftingRecipe(
        "INFUSION",
        ItemStack(plants, 1, 1),
        SILVERWOOD_INFUSION_INSTABILITY,
        AspectList()
            .add(Aspect.TREE, SILVERWOOD_INFUSION_TREE)
            .add(Aspect.MAGIC, SILVERWOOD_INFUSION_MAGIC)
            .add(Aspect.ORDER, SILVERWOOD_INFUSION_ORDER),
        greatwood,
        arrayOf(
            ItemStack(resources, 1, SALIS_MUNDUS_META),
            ItemStack(Items.diamond),
            ItemStack(resources, 1, SALIS_MUNDUS_META),
            ItemStack(Items.diamond),
        ),
    )
}
