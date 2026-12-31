package ooen.vessel

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import com.gtnewhorizon.gtnhlib.blockpos.IBlockPos
import com.gtnewhorizon.gtnhlib.util.data.BlockMeta
import com.gtnewhorizon.gtnhlib.util.data.ImmutableBlockMeta
import cpw.mods.fml.common.registry.GameRegistry
import kotlin.math.pow
import net.minecraft.block.Block
import net.minecraft.entity.EntityList
import net.minecraft.entity.EntityLiving
import net.minecraft.entity.monster.EntitySlime
import net.minecraft.init.Blocks
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.MathHelper
import net.minecraft.world.EnumDifficulty
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.IFluidBlock
import net.minecraftforge.fluids.IFluidHandler
import ooen.core.blockExists
import ooen.core.getBlock
import ooen.core.getBlockMetadata
import ooen.core.getTileEntity
import ooen.core.isAirBlock
import ooen.core.setBlock
import ooen.core.setBlockToAir

private const val RAIN_COLLECTION_INTERVAL = 20L
private const val RAIN_WATER_PER_INTERVAL = 20
private const val WITCH_WATER_MUSHROOM_CHANCE = 0.005
private const val REACTION_MOB_SPAWN_ATTEMPTS = 4
private const val REACTION_MOB_SPAWN_RADIUS = 4.0
private const val MOB_SPAWNER_PARTICLES_EVENT = 2004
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

internal fun fluidInBlock(block: Block): Fluid? =
    when (block) {
        Blocks.water,
        Blocks.flowing_water -> FluidRegistry.WATER

        Blocks.lava,
        Blocks.flowing_lava -> FluidRegistry.LAVA

        is IFluidBlock -> block.fluid

        else -> FluidRegistry.lookupFluidForBlock(block)
    }

internal interface VesselWorld {
    val isRemote: Boolean
    val isPeaceful: Boolean
    val totalWorldTime: Long
    val blockBelow: ImmutableBlockMeta

    fun collectRain(tank: IFluidHandler)

    fun mixFluidAbove(
        kind: VesselKind,
        fluid: Fluid,
    ): Block?

    fun nearbyMycelium(): Int

    fun maybeGrowMushroom()

    fun spawnReactionMobs(mob: VesselAlchemy.Mob)

    fun spawnMob(entityName: String): Boolean

    fun isTilePresent(tile: TileEntity): Boolean

    fun applySeepage(fluid: FluidStack): Int
}

internal class ForgeVesselWorld(
    private val world: World,
    private val pos: BlockPos,
) : VesselWorld {
    override val isRemote: Boolean
        get() = world.isRemote

    override val isPeaceful: Boolean
        get() = world.difficultySetting == EnumDifficulty.PEACEFUL

    override val totalWorldTime: Long
        get() = world.totalWorldTime

    override val blockBelow: ImmutableBlockMeta
        get() {
            val below = pos.down()
            return BlockMeta(world.getBlock(below), world.getBlockMetadata(below))
        }

    override fun collectRain(tank: IFluidHandler) {
        if (world.totalWorldTime % RAIN_COLLECTION_INTERVAL != 0L || !world.isRaining) return
        if (
            world.provider.canDoRainSnowIce(world.getChunkFromBlockCoords(pos.x, pos.z)) &&
                world.canLightningStrikeAt(pos.x, pos.y + 1, pos.z)
        ) {
            tank.fill(
                ForgeDirection.UP,
                FluidStack(FluidRegistry.WATER, RAIN_WATER_PER_INTERVAL),
                true,
            )
        }
    }

    override fun mixFluidAbove(
        kind: VesselKind,
        fluid: Fluid,
    ): Block? {
        val above = pos.up()
        val rule =
            VesselAlchemy.matchFluidAbove(kind, fluid, fluidInBlock(world.getBlock(above)))
                ?: return null
        val output = rule.resolveOutput()
        return when {
            output == null -> null
            !rule.consumesAboveSource -> output
            world.getBlockMetadata(above) == 0 && world.setBlockToAir(above) -> output
            else -> null
        }
    }

    override fun nearbyMycelium(): Int {
        var count = 0
        for (near in
            BlockPos.getAllInBox(pos.x - 2, pos.y, pos.z - 2, pos.x + 2, pos.y, pos.z + 2)) {
            if (!world.blockExists(near)) continue
            if (world.getBlock(near.down()) == Blocks.mycelium) count++
            if (world.getBlock(near) == Blocks.mycelium) count++
        }
        return count
    }

    override fun maybeGrowMushroom() {
        if (world.rand.nextDouble() >= WITCH_WATER_MUSHROOM_CHANCE) return
        for (target in
            BlockPos.getAllInBox(pos.x - 1, pos.y, pos.z - 1, pos.x + 1, pos.y, pos.z + 1)) {
            val canGrow =
                world.blockExists(target) &&
                    world.getBlock(target.down()) == Blocks.mycelium &&
                    world.isAirBlock(target)
            if (!canGrow) continue
            val mushroom =
                if (world.rand.nextBoolean()) Blocks.brown_mushroom else Blocks.red_mushroom
            world.setBlock(target, mushroom)
            return
        }
    }

    override fun spawnReactionMobs(mob: VesselAlchemy.Mob) {
        if (isPeaceful) return
        repeat(REACTION_MOB_SPAWN_ATTEMPTS) {
            val entity = EntityList.createEntityByName(mob.name, world) as? EntityLiving ?: return
            if (entity is EntitySlime) {
                val tag = NBTTagCompound().also(entity::writeEntityToNBT)
                tag.setInteger("Size", 0)
                entity.readEntityFromNBT(tag)
                entity.health = entity.maxHealth
            }

            fun offset(
                base: Int,
                center: Double,
            ): Int =
                MathHelper.floor_double(
                    base +
                        (world.rand.nextDouble() - world.rand.nextDouble()) *
                            REACTION_MOB_SPAWN_RADIUS +
                        center
                )

            val spawnPos = BlockPos(offset(pos.x, 0.5), offset(pos.y, 0.0), offset(pos.z, 0.5))
            if (spawnPos.y !in 0..<world.height || !world.blockExists(spawnPos)) {
                return@repeat
            }
            entity.setPosition(
                spawnPos.x.toDouble(),
                spawnPos.y.toDouble(),
                spawnPos.z.toDouble(),
            )
            if (
                world.getCollidingBoundingBoxes(entity, entity.boundingBox).isEmpty() &&
                    world.spawnEntityInWorld(entity)
            ) {
                world.playAuxSFX(MOB_SPAWNER_PARTICLES_EVENT, pos.x, pos.y, pos.z, 0)
                entity.spawnExplosionParticle()
                if (mob.singleSpawn) return
            }
        }
    }

    override fun spawnMob(entityName: String): Boolean {
        val mob = EntityList.createEntityByName(entityName, world) as? EntityLiving ?: return false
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

    override fun isTilePresent(tile: TileEntity): Boolean = world.getTileEntity(pos) === tile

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
        val raining =
            world.isRaining && world.canLightningStrikeAt(target.x, target.y + 1, target.z)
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
