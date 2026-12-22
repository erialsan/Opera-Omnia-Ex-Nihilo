package ooen.fundamentum

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import com.gtnewhorizon.gtnhlib.blockpos.IBlockPos
import cpw.mods.fml.common.registry.GameRegistry
import kotlin.math.pow
import net.minecraft.block.Block
import net.minecraft.entity.EntityList
import net.minecraft.entity.EntityLiving
import net.minecraft.init.Blocks
import net.minecraft.world.EnumDifficulty
import net.minecraft.world.World
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.core.blockExists
import ooen.core.canLightningStrikeAt
import ooen.core.getBlock
import ooen.core.getBlockMetadata
import ooen.core.getTileEntity
import ooen.core.setBlock
import ooen.vessel.*

private const val SEEPAGE_INTERVAL = 20L
private const val SEEPAGE_CHANCE_PER_TICK = 0.00006
private const val RAIN_SEEPAGE_MULTIPLIER = 3
private const val MOSSY_STONE_BRICK_METADATA = 1
private const val LIGHT_SEEPAGE = BUCKET_VOLUME / 10
private const val HEAVY_SEEPAGE = BUCKET_VOLUME / 2

private data class Seepage(
    val block: Block,
    val metadata: Int = 0,
    val cost: Int = 0,
)

internal interface BarrelWorld {
    val isRemote: Boolean
    val isPeaceful: Boolean

    fun collectRain(barrel: BarrelContents)

    fun mixFluidAbove(fluid: Fluid): Block?

    fun nearbyMycelium(): Int

    fun maybeGrowMushroom()

    fun isMyceliumBelow(): Boolean

    fun spawnReactionMobs(mob: VesselAlchemy.Mob)

    fun spawnDoll(doll: SummoningDoll): Boolean

    fun isBarrelPresent(barrel: BarrelContents): Boolean

    fun applySeepage(fluid: FluidStack): Int
}

internal class ForgeBarrelWorld(
    private val world: World,
    private val pos: BlockPos,
) : BarrelWorld {
    override val isRemote: Boolean
        get() = world.isRemote

    override val isPeaceful: Boolean
        get() = world.difficultySetting == EnumDifficulty.PEACEFUL

    override fun collectRain(barrel: BarrelContents) {
        collectRainWater(barrel, world, pos)
    }

    override fun mixFluidAbove(fluid: Fluid): Block? =
        world.mixFluidAbove(pos.up(), VesselKind.BARREL, fluid)

    override fun nearbyMycelium(): Int = world.countNearbyMycelium(pos)

    override fun maybeGrowMushroom() {
        world.maybeGrowMushroom(pos)
    }

    override fun isMyceliumBelow(): Boolean = world.getBlock(pos.down()) === Blocks.mycelium

    override fun spawnReactionMobs(mob: VesselAlchemy.Mob) {
        world.spawnReactionMobs(pos, mob)
    }

    override fun spawnDoll(doll: SummoningDoll): Boolean {
        val mob =
            EntityList.createEntityByName(doll.entityName, world) as? EntityLiving ?: return false
        mob.setLocationAndAngles(
            pos.x + 0.5,
            pos.y + 1.0,
            pos.z + 0.5,
            world.rand.nextFloat() * 360f,
            0f,
        )
        val collisionFree =
            world.getCollidingBoundingBoxes(mob, mob.boundingBox).isEmpty() &&
                world.checkNoEntityCollision(mob.boundingBox)
        return collisionFree && !world.isAnyLiquid(mob.boundingBox) && world.spawnEntityInWorld(mob)
    }

    override fun isBarrelPresent(barrel: BarrelContents): Boolean =
        world.getTileEntity(pos) === barrel

    override fun applySeepage(fluid: FluidStack): Int {
        if ((world.totalWorldTime + pos.x + pos.z) % SEEPAGE_INTERVAL != 0L) return 0
        val type = fluid.getFluid()
        if (
            type !== FluidRegistry.WATER &&
                type.name != WITCH_WATER_NAME &&
                type.name != BLOOD_FLUID_NAME
        ) {
            return 0
        }
        var remaining = fluid.amount
        var drained = 0
        val belowY = pos.y - 1
        for (target in
            BlockPos.getAllInBox(pos.x - 1, belowY, pos.z - 1, pos.x + 1, belowY, pos.z + 1)) {
            if (remaining <= 0) break
            val cost = applySeepageAt(type, remaining, target)
            if (cost > 0) {
                remaining -= cost
                drained += cost
            }
        }
        return drained
    }

    private fun applySeepageAt(
        fluid: Fluid,
        available: Int,
        target: IBlockPos,
    ): Int {
        if (!world.blockExists(target)) return 0
        val replacement =
            seepageResult(fluid, world.getBlock(target), world.getBlockMetadata(target)) ?: return 0
        if (replacement.cost > available) return 0
        val chance = SEEPAGE_CHANCE_PER_TICK * available / BUCKET_VOLUME
        val raining = world.isRaining && world.canLightningStrikeAt(target.up())
        val tickChance = if (raining) chance * RAIN_SEEPAGE_MULTIPLIER else chance
        val intervalChance = 1.0 - (1.0 - tickChance).pow(SEEPAGE_INTERVAL.toInt())
        val applied =
            world.rand.nextDouble() < intervalChance &&
                world.setBlock(target, replacement.block, replacement.metadata, 3)
        return if (applied) replacement.cost else 0
    }
}

private fun seepageResult(
    fluid: Fluid,
    block: Block,
    metadata: Int,
): Seepage? =
    when (fluid.name) {
        WITCH_WATER_NAME -> {
            witchWaterSeepage(block, metadata)
        }

        BLOOD_FLUID_NAME -> {
            when (block) {
                Blocks.cobblestone -> Seepage(Blocks.netherrack, cost = LIGHT_SEEPAGE)
                Blocks.gravel -> crushedNetherSeepage(LIGHT_SEEPAGE / 2)
                else -> null
            }
        }

        FluidRegistry.WATER.name -> {
            when {
                block === Blocks.cobblestone -> {
                    Seepage(Blocks.mossy_cobblestone)
                }

                block === Blocks.stonebrick && metadata == 0 -> {
                    Seepage(Blocks.stonebrick, MOSSY_STONE_BRICK_METADATA)
                }

                else -> {
                    null
                }
            }
        }

        else -> {
            null
        }
    }

private fun witchWaterSeepage(
    block: Block,
    metadata: Int,
): Seepage? =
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
        2 -> {
            Seepage(Blocks.mycelium, cost = HEAVY_SEEPAGE)
        }

        1 -> {
            GameRegistry.findBlock("etfuturum", "soul_soil")?.let {
                Seepage(it, cost = HEAVY_SEEPAGE)
            }
        }

        else -> {
            null
        }
    }

private fun crushedNetherSeepage(cost: Int): Seepage? =
    GameRegistry.findBlock("ooen_malleus", "crushed_netherrack")?.let { Seepage(it, cost = cost) }
