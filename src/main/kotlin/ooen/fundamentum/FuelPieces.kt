package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.item.Item

private const val SINGLE_SMELT_TICKS = 200

internal fun registerFuelPieces() {
    val coal = registerFuelPiece("coal_piece")
    val charcoal = registerFuelPiece("charcoal_piece")
    GameRegistry.registerFuelHandler { stack ->
        if (stack?.item === coal || stack?.item === charcoal) SINGLE_SMELT_TICKS else 0
    }
}

private fun registerFuelPiece(id: String): Item {
    val piece =
        Item()
            .setUnlocalizedName("ooen.$id")
            .setTextureName("ooen_fundamentum:coal_piece")
            .setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerItem(piece, id)
    return piece
}
