package ooen.fundamentum

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.init.Blocks
import net.minecraft.world.ColorizerFoliage
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import ooen.client.OpenBlockRenderer
import ooen.client.OpenBlockRenderer.Surface

@SideOnly(Side.CLIENT)
internal object BarrelRenderer {
    fun registerIcons(register: IIconRegister) {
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
                OpenBlockRenderer.productSurface(state.product, FILL_TOP)
            }

            is BarrelState.Liquid -> {
                OpenBlockRenderer.fluidSurface(
                    state.fluid.getFluid(),
                    heightFor(state.fluid.amount / BUCKET_VOLUME.toDouble()),
                    amount = state.fluid.amount,
                )
            }

            is BarrelState.Brewing -> {
                OpenBlockRenderer.fluidSurface(
                    state.fluid.getFluid(),
                    heightFor(state.fluid.amount / BUCKET_VOLUME.toDouble()),
                    brewingProgress = state.progress,
                    amount = state.fluid.amount,
                )
            }

            is BarrelState.Curdling -> {
                OpenBlockRenderer.fluidSurface(
                    state.fluid.getFluid(),
                    heightFor(state.fluid.amount / BUCKET_VOLUME.toDouble()),
                    amount = state.fluid.amount,
                )
            }

            is BarrelState.Summoning -> {
                OpenBlockRenderer.fluidSurface(
                    state.fluid.getFluid(),
                    heightFor(state.fluid.amount / BUCKET_VOLUME.toDouble()),
                    amount = state.fluid.amount,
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

    private const val FILL_TOP = 15.0 / 16
}
