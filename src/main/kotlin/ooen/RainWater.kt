package ooen

import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.IFluidHandler

private const val RAIN_COLLECTION_INTERVAL = 20L
private const val RAIN_WATER_PER_INTERVAL = 20

internal fun collectRainWater(
    tank: IFluidHandler,
    world: World,
    x: Int,
    y: Int,
    z: Int,
) {
    if (world.totalWorldTime % RAIN_COLLECTION_INTERVAL != 0L || !world.isRaining) return
    if (
        world.provider.canDoRainSnowIce(world.getChunkFromBlockCoords(x, z)) &&
            world.canLightningStrikeAt(x, y + 1, z)
    ) {
        tank.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, RAIN_WATER_PER_INTERVAL), true)
    }
}
