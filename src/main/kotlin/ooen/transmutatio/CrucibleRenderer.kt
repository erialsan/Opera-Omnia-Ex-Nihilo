package ooen.transmutatio

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.init.Blocks
import net.minecraft.world.ColorizerFoliage
import ooen.client.OpenBlockRenderer
import ooen.client.OpenBlockRenderer.Part
import ooen.client.OpenBlockRenderer.Surface

@SideOnly(Side.CLIENT)
internal object CrucibleRenderer {
    fun register(): Int =
        OpenBlockRenderer.register(parts, INNER_MIN, INNER_MAX) { block, world, x, y, z, _ ->
            val contents = world.getTileEntity(x, y, z) as? CrucibleContents
            if (block !is Crucible || contents == null || contents.total == 0) null
            else {
                val height = BASE + (FULL_HEIGHT - BASE) * contents.total / CRUCIBLE_CAPACITY
                val surface =
                    if (contents.fluidAmount > 0) {
                        if (block.isWooden) Blocks.water else Blocks.lava
                    } else if (block.isWooden) Blocks.leaves else Blocks.cobblestone
                val color =
                    if (surface == Blocks.leaves) ColorizerFoliage.getFoliageColorBasic()
                    else 0xFFFFFF
                Surface(surface.getIcon(1, 0), height, color)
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
