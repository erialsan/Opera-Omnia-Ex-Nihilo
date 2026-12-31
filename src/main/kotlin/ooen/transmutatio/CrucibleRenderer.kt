package ooen.transmutatio

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.init.Blocks
import net.minecraft.world.ColorizerFoliage
import net.minecraftforge.fluids.FluidRegistry
import ooen.client.OpenBlockRenderer
import ooen.client.OpenBlockRenderer.Surface

@SideOnly(Side.CLIENT)
internal object CrucibleRenderer {
    fun register() {
        OpenBlockRenderer.registerModels("ooen_transmutatio")
        OpenBlockRenderer.registerContents(
            CRUCIBLE_INNER_MIN..CRUCIBLE_INNER_MAX,
            CrucibleContents::class.java,
        ) { contents ->
            val block = contents.blockType as? Crucible ?: return@registerContents null
            contents.product?.let {
                return@registerContents OpenBlockRenderer.productSurface(it, FULL_HEIGHT)
            }
            if (contents.total == 0) return@registerContents null
            val fraction = contents.total.coerceAtMost(block.capacity).toDouble() / block.capacity
            val height = CRUCIBLE_BASE + (FULL_HEIGHT - CRUCIBLE_BASE) * fraction
            val fluid = contents.fluid
            val brewing = contents.witchWaterProgress
            if (brewing != null) {
                return@registerContents OpenBlockRenderer.brewingSurface(brewing, height)
            }

            val solidBlock = if (block.isWooden) Blocks.leaves else Blocks.cobblestone
            val solidColor =
                if (block.isWooden) ColorizerFoliage.getFoliageColorBasic() else 0xFFFFFF
            val solid = Surface(solidBlock.getIcon(1, 0), height, solidColor)
            if (fluid == null || contents.fluidAmount == 0) return@registerContents solid
            val fallback = if (fluid == FluidRegistry.WATER) Blocks.water else Blocks.lava
            val melted =
                OpenBlockRenderer.fluidSurface(fluid, height, amount = contents.fluidAmount)
                    ?: Surface(fallback.getIcon(1, 0), height)
            if (contents.pending == 0) {
                melted
            } else {
                Surface.transition(solid, melted, contents.fluidAmount * 100 / contents.total)
            }
        }
    }

    private const val FULL_HEIGHT = 15.0 / 16
}
