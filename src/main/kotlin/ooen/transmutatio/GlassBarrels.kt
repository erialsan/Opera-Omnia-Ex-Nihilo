package ooen.transmutatio

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.item.ItemStack
import ooen.fundamentum.BarrelMaterial
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.Fundamentum
import ooen.vessel.VesselItem

internal fun registerGlassBarrels() {
    val glass = glassBarrel("glass_barrel", Blocks.glass)
    GameRegistry.registerBlock(glass, VesselItem::class.java, "glass_barrel")
    addGlassBarrelRecipe(glass, Blocks.glass, Blocks.glass_pane, 0)

    val stained = glassBarrel("stained_glass_barrel", Blocks.stained_glass)
    GameRegistry.registerBlock(stained, VesselItem::class.java, "stained_glass_barrel")
    for (metadata in 0..15) {
        addGlassBarrelRecipe(stained, Blocks.stained_glass, Blocks.stained_glass_pane, metadata)
    }
}

private fun glassBarrel(
    id: String,
    glass: Block,
): Block =
    CompostBarrel(null, id, glass to 0, kind = BarrelMaterial.GLASS)
        .setCreativeTab(Fundamentum.creativeTab)

private fun addGlassBarrelRecipe(
    barrel: Block,
    glass: Block,
    pane: Block,
    metadata: Int,
) {
    GameRegistry.addShapedRecipe(
        ItemStack(barrel, 1, metadata),
        "G G",
        "G G",
        "GPG",
        'G',
        ItemStack(glass, 1, metadata),
        'P',
        ItemStack(pane, 1, metadata),
    )
}
