package ooen.transmutatio

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import ooen.fundamentum.BarrelMaterial
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.Fundamentum
import ooen.vessel.VesselItem

internal fun registerGlassBarrels() {
    val glass = glassBarrel("glass_barrel", Blocks.glass)
    GameRegistry.registerBlock(glass, VesselItem::class.java, "glass_barrel")

    val stained = glassBarrel("stained_glass_barrel", Blocks.stained_glass)
    GameRegistry.registerBlock(stained, VesselItem::class.java, "stained_glass_barrel")
}

private fun glassBarrel(
    id: String,
    glass: Block,
): Block =
    CompostBarrel(null, id, glass to 0, kind = BarrelMaterial.GLASS)
        .setCreativeTab(Fundamentum.creativeTab)
