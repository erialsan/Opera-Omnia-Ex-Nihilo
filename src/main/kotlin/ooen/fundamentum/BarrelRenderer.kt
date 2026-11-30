package ooen.fundamentum

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.util.IIcon
import net.minecraft.world.ColorizerFoliage
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import ooen.client.OpenBlockRenderer
import ooen.client.OpenBlockRenderer.Part
import ooen.client.OpenBlockRenderer.Surface

@SideOnly(Side.CLIENT)
internal object BarrelRenderer {
    private lateinit var witchWater: IIcon

    fun registerIcons(register: IIconRegister) {
        witchWater = register.registerIcon("ooen_transmutatio:witch_water_still")
    }

    fun register(): Int =
        OpenBlockRenderer.register(parts, INNER_MIN, INNER_MAX) { _, world, x, y, z, _ ->
            val barrel = world.getTileEntity(x, y, z) as? BarrelContents
            val fill = barrel?.fillState ?: 0
            val brewing = barrel?.witchWaterProgress
            val fraction =
                barrel?.liquid?.amount?.div(BUCKET_VOLUME.toDouble())
                    ?: fill.coerceAtMost(COMPOST_CAPACITY).toDouble() / COMPOST_CAPACITY
            val height = FLOOR_TOP + (FILL_TOP - FLOOR_TOP) * fraction
            when {
                fill == 0 -> null
                brewing != null && fill == BARREL_WATER -> {
                    val icon = if (brewing < 50) Blocks.water.getIcon(1, 0) else witchWater
                    val shade = 255 * kotlin.math.abs(50 - brewing) / 50
                    Surface(icon, height, (shade shl 16) or (shade shl 8) or shade)
                }
                fill == BARREL_WITCH_WATER -> Surface(witchWater, height)
                fill == BARREL_EXTRA_FLUID -> {
                    val fluid = barrel?.liquid?.getFluid()
                    fluid?.stillIcon?.let { Surface(it, height, fluid.color) }
                }
                fill == BARREL_EXTRA_PRODUCT -> {
                    val product = barrel?.product
                    product?.let {
                        val block =
                            if (it.item == Items.quartz) Blocks.quartz_block
                            else Block.getBlockFromItem(it.item)
                        Surface(
                            block.getIcon(1, it.itemDamage) ?: Blocks.stone.getIcon(1, 0),
                            height,
                            block.getRenderColor(it.itemDamage),
                        )
                    }
                }
                fill == BARREL_WATER -> Surface(Blocks.water.getIcon(1, 0), height)
                fill == BARREL_LAVA -> Surface(Blocks.lava.getIcon(1, 0), height)
                else ->
                    Surface(
                        Blocks.leaves.getIcon(1, 0),
                        height,
                        ColorizerFoliage.getFoliageColorBasic(),
                    )
            }
        }

    private const val OUTER_MIN = 2.0 / 16
    private const val OUTER_MAX = 14.0 / 16
    private const val INNER_MIN = 3.0 / 16
    private const val INNER_MAX = 13.0 / 16
    private const val FLOOR_TOP = 2.0 / 16
    private const val FILL_TOP = 15.0 / 16

    private val parts =
        listOf(
            Part(OUTER_MIN, 0.0, OUTER_MIN, OUTER_MAX, FLOOR_TOP, OUTER_MAX),
            Part(OUTER_MIN, FLOOR_TOP, OUTER_MIN, OUTER_MAX, 1.0, INNER_MIN),
            Part(OUTER_MIN, FLOOR_TOP, INNER_MAX, OUTER_MAX, 1.0, OUTER_MAX),
            Part(OUTER_MIN, FLOOR_TOP, INNER_MIN, INNER_MIN, 1.0, INNER_MAX),
            Part(INNER_MAX, FLOOR_TOP, INNER_MIN, OUTER_MAX, 1.0, INNER_MAX),
        )
}
