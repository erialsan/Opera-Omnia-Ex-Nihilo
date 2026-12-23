package ooen.fundamentum

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.util.IIcon
import net.minecraft.world.ColorizerFoliage
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import ooen.client.OpenBlockRenderer
import ooen.client.OpenBlockRenderer.Surface
import ooen.vessel.WITCH_WATER_NAME

@SideOnly(Side.CLIENT)
internal object BarrelRenderer {
    private lateinit var witchWater: IIcon

    fun registerIcons(register: IIconRegister) {
        witchWater = register.registerIcon("ooen_transmutatio:witch_water_still")
        BarrelMilking.registerIcons(register)
    }

    fun register(): Int {
        OpenBlockRenderer.registerModels("ooen_fundamentum")
        OpenBlockRenderer.registerContents(
            BARREL_INNER_MIN..BARREL_INNER_MAX,
            BarrelContents::class.java,
            BARREL_FLOOR_TOP,
            ::contentsSurface,
        )
        return OpenBlockRenderer.registerShellFallback(BARREL_PARTS)
    }

    private fun contentsSurface(barrel: BarrelContents): Surface? {
        fun heightFor(fraction: Double): Double =
            BARREL_FLOOR_TOP + (FILL_TOP - BARREL_FLOOR_TOP) * fraction

        return when (val state = barrel.state) {
            BarrelState.Empty -> {
                null
            }

            is BarrelState.Solid -> {
                productSurface(state.product, FILL_TOP)
            }

            is BarrelState.Liquid -> {
                liquidSurface(
                    state.fluid.getFluid(),
                    null,
                    heightFor(state.fluid.amount / BUCKET_VOLUME.toDouble()),
                )
            }

            is BarrelState.Brewing -> {
                liquidSurface(
                    state.fluid.getFluid(),
                    state.progress,
                    heightFor(state.fluid.amount / BUCKET_VOLUME.toDouble()),
                )
            }

            is BarrelState.Curdling -> {
                liquidSurface(
                    state.fluid.getFluid(),
                    null,
                    heightFor(state.fluid.amount / BUCKET_VOLUME.toDouble()),
                )
            }

            is BarrelState.Summoning -> {
                liquidSurface(
                    state.fluid.getFluid(),
                    null,
                    heightFor(state.fluid.amount / BUCKET_VOLUME.toDouble()),
                )
            }

            is BarrelState.Composting -> {
                val height = heightFor(state.fill / COMPOST_CAPACITY.toDouble())
                val leaves =
                    Surface(
                        Blocks.leaves.getIcon(1, 0),
                        height,
                        ColorizerFoliage.getFoliageColorBasic(),
                    )
                val progress = state.progress
                if (progress > 0) {
                    Surface.transition(leaves, Surface(Blocks.dirt.getIcon(1, 0), height), progress)
                } else {
                    leaves
                }
            }
        }
    }

    fun productSurface(
        product: ItemStack,
        height: Double,
    ): Surface {
        val block =
            if (product.item == Items.quartz) {
                Blocks.quartz_block
            } else {
                Block.getBlockFromItem(product.item)
            }
        return Surface(
            block.getIcon(1, product.itemDamage) ?: Blocks.stone.getIcon(1, 0),
            height,
            block.getRenderColor(product.itemDamage),
        )
    }

    private fun liquidSurface(
        fluid: Fluid,
        brewing: Int?,
        height: Double,
    ): Surface? =
        when (fluid.name) {
            WITCH_WATER_NAME -> {
                Surface(witchWater, height)
            }

            "water" -> {
                brewing?.let { brewingSurface(it, height) }
                    ?: Surface(Blocks.water.getIcon(1, 0), height)
            }

            "lava" -> {
                Surface(Blocks.lava.getIcon(1, 0), height)
            }

            else -> {
                fluid.stillIcon?.let { Surface(it, height, fluid.color) }
            }
        }

    fun brewingSurface(
        progress: Int,
        height: Double,
    ): Surface =
        Surface.transition(
            Surface(Blocks.water.getIcon(1, 0), height),
            Surface(witchWater, height),
            progress,
        )

    private const val FILL_TOP = 15.0 / 16
}
