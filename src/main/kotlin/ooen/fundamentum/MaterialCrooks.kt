package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.Item.ToolMaterial
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.ShapedOreRecipe

private const val STONE_CROOK_DURABILITY = 128
private const val IRON_CROOK_DURABILITY = 256
private const val GOLD_CROOK_DURABILITY = 32
private const val DIAMOND_CROOK_DURABILITY = 2048

private enum class CrookMaterial(
    val id: String,
    val ingredient: Item,
    val durability: Int,
    val toolMaterial: ToolMaterial,
) {
    STONE("stone", Item.getItemFromBlock(Blocks.stone), STONE_CROOK_DURABILITY, ToolMaterial.STONE),
    IRON("iron", Items.iron_ingot, IRON_CROOK_DURABILITY, ToolMaterial.IRON),
    GOLD("gold", Items.gold_ingot, GOLD_CROOK_DURABILITY, ToolMaterial.GOLD),
    DIAMOND("diamond", Items.diamond, DIAMOND_CROOK_DURABILITY, ToolMaterial.EMERALD),
}

private class MaterialCrook(private val material: CrookMaterial) :
    Crook(material.durability, material.toolMaterial.efficiencyOnProperMaterial) {

    override fun getIsRepairable(tool: ItemStack, ingredient: ItemStack): Boolean =
        ingredient.item === material.ingredient && ingredient.itemDamage == 0
}

internal fun registerMaterialCrooks() {
    for (material in CrookMaterial.entries) {
        val id = "${material.id}_crook"
        val crook =
            MaterialCrook(material)
                .setUnlocalizedName("ooen.$id")
                .setTextureName("ooen_fundamentum:$id")
                .setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerItem(crook, id)
        GameRegistry.addRecipe(
            ShapedOreRecipe(ItemStack(crook), "MM", " M", " M", 'M', material.ingredient)
        )
    }
}
