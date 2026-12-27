package ooen.transmutatio

import com.gtnewhorizon.gtnhlib.api.blockstate.IBlockWithProperties
import com.gtnewhorizon.gtnhlib.api.blockstate.MetaProperty
import com.gtnewhorizon.gtnhlib.api.blockstate.PropertyDefinition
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

internal enum class StainedGlassColor {
    WHITE,
    ORANGE,
    MAGENTA,
    LIGHT_BLUE,
    YELLOW,
    LIME,
    PINK,
    GRAY,
    SILVER,
    CYAN,
    PURPLE,
    BLUE,
    BROWN,
    GREEN,
    RED,
    BLACK,
}

internal val STAINED_GLASS_COLORS = StainedGlassColor.entries.map { it.name.lowercase() }

@Suppress(
    "SpreadOperator"
) // One-time startup registration; GTNHLib MetaProperty.ofEnum takes varargs.
internal val STAINED_GLASS_COLOR: MetaProperty<StainedGlassColor> =
    MetaProperty.ofEnum(
        "color",
        MetaProperty.bits(0, 3),
        *StainedGlassColor.entries.toTypedArray(),
    )

internal fun registerGlassBarrels() {
    val glass = glassBarrel("glass_barrel", Blocks.glass)
    GameRegistry.registerBlock(glass, VesselItem::class.java, "glass_barrel")

    val stained = StainedGlassBarrel().setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerBlock(stained, VesselItem::class.java, "stained_glass_barrel")
    // GTNHLib 0.12.26 ModelRegistry/StateModelMap still reads legacy BlockPropertyRegistry
    // states for JSON blockstate variant selection (color=...).
    registerLegacyStainedGlassColor(stained)
}

@Suppress("DEPRECATION")
private fun registerLegacyStainedGlassColor(stained: Block) {
    BlockPropertyRegistry.registerBlockItemProperty(
        stained,
        IntegerBlockProperty.meta("color").map(STAINED_GLASS_COLORS),
    )
}

internal class StainedGlassBarrel :
    CompostBarrel(
        null,
        "stained_glass_barrel",
        BlockMeta(Blocks.stained_glass, 0),
        kind = BarrelMaterial.GLASS,
    ),
    IBlockWithProperties {
    override fun defineProperties(builder: PropertyDefinition.Builder) {
        builder.add(STAINED_GLASS_COLOR)
        builder.addItemReader { stack, state ->
            val color =
                StainedGlassColor.entries.getOrNull(stack.itemDamage) ?: return@addItemReader state
            state.with(STAINED_GLASS_COLOR, color)
        }
    }
}

private fun glassBarrel(
    id: String,
    glass: Block,
): Block =
    CompostBarrel(null, id, BlockMeta(glass, 0), kind = BarrelMaterial.GLASS)
        .setCreativeTab(Fundamentum.creativeTab)
