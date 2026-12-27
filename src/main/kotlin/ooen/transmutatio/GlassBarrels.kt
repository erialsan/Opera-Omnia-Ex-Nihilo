package ooen.transmutatio

import com.gtnewhorizon.gtnhlib.blockstate.properties.IntegerBlockProperty
import com.gtnewhorizon.gtnhlib.blockstate.registry.BlockPropertyRegistry
import com.gtnewhorizon.gtnhlib.util.data.BlockMeta
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import ooen.fundamentum.BarrelMaterial
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.Fundamentum
import ooen.vessel.VesselItem

internal val STAINED_GLASS_COLORS =
    listOf(
        "white",
        "orange",
        "magenta",
        "light_blue",
        "yellow",
        "lime",
        "pink",
        "gray",
        "silver",
        "cyan",
        "purple",
        "blue",
        "brown",
        "green",
        "red",
        "black",
    )

@Suppress("DEPRECATION") // Keep GTNHLib 0.12.11+ compatibility for BlockPropertyRegistry.
internal fun registerGlassBarrels() {
    val glass = glassBarrel("glass_barrel", Blocks.glass)
    GameRegistry.registerBlock(glass, VesselItem::class.java, "glass_barrel")

    val stained = glassBarrel("stained_glass_barrel", Blocks.stained_glass)
    GameRegistry.registerBlock(stained, VesselItem::class.java, "stained_glass_barrel")
    BlockPropertyRegistry.registerBlockItemProperty(
        stained,
        IntegerBlockProperty.meta("color").map(STAINED_GLASS_COLORS),
    )
}

private fun glassBarrel(
    id: String,
    glass: Block,
): Block =
    CompostBarrel(null, id, BlockMeta(glass, 0), kind = BarrelMaterial.GLASS)
        .setCreativeTab(Fundamentum.creativeTab)
