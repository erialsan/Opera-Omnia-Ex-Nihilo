package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.item.crafting.ShapelessRecipes

private const val PIECES_PER_FUEL = 8
private const val SINGLE_SMELT_TICKS = 200

internal fun registerFuelPieces() {
    val coal = registerFuelPiece("coal_piece", 0)
    val charcoal = registerFuelPiece("charcoal_piece", 1)
    GameRegistry.registerFuelHandler { stack ->
        if (stack?.item === coal || stack?.item === charcoal) SINGLE_SMELT_TICKS else 0
    }
}

private fun registerFuelPiece(
    id: String,
    coalMetadata: Int,
): Item {
    val piece =
        Item()
            .setUnlocalizedName("ooen.$id")
            .setTextureName("ooen_fundamentum:coal_piece")
            .setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerItem(piece, id)
    val fuel = ItemStack(Items.coal, 1, coalMetadata)
    GameRegistry.addShapelessRecipe(ItemStack(piece, PIECES_PER_FUEL), fuel)
    GameRegistry.addRecipe(ShapelessRecipes(fuel, List(PIECES_PER_FUEL) { ItemStack(piece) }))
    return piece
}
