package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import kotlin.math.pow
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.world.World
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import ooen.BLOOD_FLUID_NAME
import ooen.WITCH_WATER_NAME

private const val SEEPAGE_INTERVAL = 20L
private const val SEEPAGE_CHANCE_PER_TICK = 0.00006
private const val RAIN_SEEPAGE_MULTIPLIER = 3
private const val MOSSY_STONE_BRICK_METADATA = 1

private data class Seepage(
    val block: Block,
    val metadata: Int = 0,
    val cost: Int = 0,
)

private const val LIGHT_SEEPAGE = BUCKET_VOLUME / 10
private const val HEAVY_SEEPAGE = BUCKET_VOLUME / 2

internal fun World.applyBarrelSeepage(barrel: BarrelContents, x: Int, y: Int, z: Int) {
    if ((totalWorldTime + x + z) % SEEPAGE_INTERVAL != 0L) return
    val liquid = barrel.liquid ?: return
    val fluid = liquid.getFluid()
    if (
        fluid !== FluidRegistry.WATER &&
            fluid.name != WITCH_WATER_NAME &&
            fluid.name != BLOOD_FLUID_NAME
    )
        return

    for (targetX in x - 1..x + 1) {
        for (targetZ in z - 1..z + 1) {
            applySeepageAt(barrel, targetX, y - 1, targetZ)
        }
    }
}

private fun World.applySeepageAt(barrel: BarrelContents, x: Int, y: Int, z: Int) {
    if (!blockExists(x, y, z)) return
    val liquid = barrel.liquid ?: return
    val replacement =
        seepageResult(liquid.getFluid(), getBlock(x, y, z), getBlockMetadata(x, y, z)) ?: return
    if (replacement.cost > liquid.amount) return
    val chance = SEEPAGE_CHANCE_PER_TICK * liquid.amount / BUCKET_VOLUME
    val raining = isRaining && canLightningStrikeAt(x, y + 1, z)
    val tickChance = if (raining) chance * RAIN_SEEPAGE_MULTIPLIER else chance
    val intervalChance = 1.0 - (1.0 - tickChance).pow(SEEPAGE_INTERVAL.toInt())
    if (
        rand.nextDouble() < intervalChance &&
            setBlock(x, y, z, replacement.block, replacement.metadata, 3)
    ) {
        barrel.drain(null, replacement.cost, true)
    }
}

private fun seepageResult(fluid: Fluid, block: Block, metadata: Int): Seepage? =
    when (fluid.name) {
        WITCH_WATER_NAME -> witchWaterSeepage(block, metadata)
        BLOOD_FLUID_NAME ->
            when (block) {
                Blocks.cobblestone -> Seepage(Blocks.netherrack, cost = LIGHT_SEEPAGE)
                Blocks.gravel -> crushedNetherSeepage(LIGHT_SEEPAGE / 2)
                else -> null
            }
        FluidRegistry.WATER.name ->
            when {
                block === Blocks.cobblestone -> Seepage(Blocks.mossy_cobblestone)
                block === Blocks.stonebrick && metadata == 0 ->
                    Seepage(Blocks.stonebrick, MOSSY_STONE_BRICK_METADATA)
                else -> null
            }
        else -> null
    }

private fun witchWaterSeepage(block: Block, metadata: Int): Seepage? =
    when (block) {
        Blocks.grass -> Seepage(Blocks.mycelium)
        Blocks.dirt -> dirtSeepage(metadata)
        Blocks.sand -> Seepage(Blocks.soul_sand, cost = HEAVY_SEEPAGE)
        Blocks.red_flower,
        Blocks.yellow_flower -> Seepage(Blocks.brown_mushroom, cost = HEAVY_SEEPAGE)
        Blocks.gravel -> crushedNetherSeepage(LIGHT_SEEPAGE)
        else -> null
    }

private fun dirtSeepage(metadata: Int): Seepage? =
    when (metadata) {
        2 -> Seepage(Blocks.mycelium, cost = HEAVY_SEEPAGE)
        1 ->
            GameRegistry.findBlock("etfuturum", "soul_soil")?.let {
                Seepage(it, cost = HEAVY_SEEPAGE)
            }
        else -> null
    }

private fun crushedNetherSeepage(cost: Int): Seepage? =
    GameRegistry.findBlock("ooen_malleus", "crushed_netherrack")?.let { Seepage(it, cost = cost) }
