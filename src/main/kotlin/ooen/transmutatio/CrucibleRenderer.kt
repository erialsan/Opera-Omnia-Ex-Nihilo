package ooen.transmutatio

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.init.Blocks
import net.minecraft.world.ColorizerFoliage
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.client.OpenBlockRenderer
import ooen.client.OpenBlockRenderer.Part
import ooen.client.OpenBlockRenderer.Surface
import ooen.fundamentum.BarrelRenderer

@SideOnly(Side.CLIENT)
internal object CrucibleRenderer {
    fun register(): Int =
        OpenBlockRenderer.registerContents(
            parts,
            INNER_MIN..INNER_MAX,
            CrucibleContents::class.java,
        ) { contents ->
            val block = contents.blockType as? Crucible ?: return@registerContents null
            contents.product?.let {
                return@registerContents BarrelRenderer.productSurface(it, FULL_HEIGHT)
            }
            if (contents.total == 0) return@registerContents null
            val fraction = contents.total.coerceAtMost(block.capacity).toDouble() / block.capacity
            val height = BASE + (FULL_HEIGHT - BASE) * fraction
            val fluid = contents.fluid
            val brewing = contents.witchWaterProgress
            if (brewing != null) {
                return@registerContents BarrelRenderer.brewingSurface(brewing, height)
            }

            val solidBlock = if (block.isWooden) Blocks.leaves else Blocks.cobblestone
            val solidColor =
                if (block.isWooden) ColorizerFoliage.getFoliageColorBasic() else 0xFFFFFF
            val solid = Surface(solidBlock.getIcon(1, 0), height, solidColor)
            if (fluid == null || contents.fluidAmount == 0) return@registerContents solid
            val liquid = FluidStack(fluid, contents.fluidAmount)
            val fallback = if (fluid == FluidRegistry.WATER) Blocks.water else Blocks.lava
            val icon = fluid.getIcon(liquid) ?: fluid.block?.getIcon(1, 0) ?: fallback.getIcon(1, 0)
            val melted = Surface(icon, height, fluid.getColor(liquid))
            if (contents.pending == 0) {
                melted
            } else {
                Surface.transition(solid, melted, contents.fluidAmount * 100 / contents.total)
            }
        }

    private const val INNER_MIN = 2.0 / 16
    private const val INNER_MAX = 14.0 / 16
    private const val NEAR_FOOT_END = 4.0 / 16
    private const val FAR_FOOT_START = 12.0 / 16
    private const val FOOT_HEIGHT = 3.0 / 16
    private const val BASE = 4.0 / 16
    private const val FULL_HEIGHT = 15.0 / 16

    private val parts =
        listOf(
            Part(0.0, FOOT_HEIGHT, 0.0, 1.0, 1.0, INNER_MIN),
            Part(0.0, FOOT_HEIGHT, INNER_MAX, 1.0, 1.0, 1.0),
            Part(0.0, FOOT_HEIGHT, INNER_MIN, INNER_MIN, 1.0, INNER_MAX),
            Part(INNER_MAX, FOOT_HEIGHT, INNER_MIN, 1.0, 1.0, INNER_MAX),
            Part(INNER_MIN, FOOT_HEIGHT, INNER_MIN, INNER_MAX, BASE, INNER_MAX),
            Part(0.0, 0.0, 0.0, NEAR_FOOT_END, FOOT_HEIGHT, INNER_MIN),
            Part(0.0, 0.0, INNER_MIN, INNER_MIN, FOOT_HEIGHT, NEAR_FOOT_END),
            Part(FAR_FOOT_START, 0.0, 0.0, 1.0, FOOT_HEIGHT, INNER_MIN),
            Part(INNER_MAX, 0.0, INNER_MIN, 1.0, FOOT_HEIGHT, NEAR_FOOT_END),
            Part(0.0, 0.0, INNER_MAX, NEAR_FOOT_END, FOOT_HEIGHT, 1.0),
            Part(0.0, 0.0, FAR_FOOT_START, INNER_MIN, FOOT_HEIGHT, INNER_MAX),
            Part(FAR_FOOT_START, 0.0, INNER_MAX, 1.0, FOOT_HEIGHT, 1.0),
            Part(INNER_MAX, 0.0, FAR_FOOT_START, 1.0, FOOT_HEIGHT, INNER_MAX),
        )
}
