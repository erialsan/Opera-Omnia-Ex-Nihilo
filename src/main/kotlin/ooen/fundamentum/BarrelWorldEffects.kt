package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import kotlin.math.pow
import net.minecraft.block.Block
import net.minecraft.entity.EntityList
import net.minecraft.entity.EntityLiving
import net.minecraft.entity.monster.EntitySlime
import net.minecraft.init.Blocks
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.MathHelper
import net.minecraft.world.EnumDifficulty
import net.minecraft.world.World
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.IFluidBlock

private const val REACTION_MOB_SPAWN_ATTEMPTS = 4
private const val REACTION_MOB_SPAWN_RADIUS = 4
private const val MOB_SPAWNER_PARTICLES_EVENT = 2004
private const val WITCH_WATER_MUSHROOM_CHANCE = 0.005
private const val SEEPAGE_INTERVAL = 20L
private const val SEEPAGE_CHANCE_PER_TICK = 0.00006
private const val RAIN_SEEPAGE_MULTIPLIER = 3
private const val MOSSY_STONE_BRICK_METADATA = 1

internal fun World.applyBarrelSeepage(liquid: FluidStack, x: Int, y: Int, z: Int) {
    if ((totalWorldTime + x + z) % SEEPAGE_INTERVAL != 0L) return
    val fluid = liquid.getFluid()
    if (fluid !== FluidRegistry.WATER && fluid.name != WITCH_WATER_NAME) return

    val chancePerTick = SEEPAGE_CHANCE_PER_TICK * liquid.amount / BUCKET_VOLUME
    for (targetX in x - 1..x + 1) {
        for (targetZ in z - 1..z + 1) {
            applySeepageAt(targetX, y - 1, targetZ, fluid, chancePerTick)
        }
    }
}

private fun World.applySeepageAt(x: Int, y: Int, z: Int, fluid: Fluid, chancePerTick: Double) {
    if (!blockExists(x, y, z)) return
    val replacement = seepageResult(fluid, getBlock(x, y, z), getBlockMetadata(x, y, z)) ?: return
    val raining = isRaining && canLightningStrikeAt(x, y + 1, z)
    val tickChance = if (raining) chancePerTick * RAIN_SEEPAGE_MULTIPLIER else chancePerTick
    val intervalChance = 1.0 - (1.0 - tickChance).pow(SEEPAGE_INTERVAL.toInt())
    if (rand.nextDouble() < intervalChance)
        setBlock(x, y, z, replacement.first, replacement.second, 3)
}

private fun seepageResult(fluid: Fluid, block: Block, metadata: Int): Pair<Block, Int>? =
    when {
        fluid.name == WITCH_WATER_NAME -> if (block === Blocks.grass) Blocks.mycelium to 0 else null
        block === Blocks.cobblestone -> Blocks.mossy_cobblestone to 0
        block === Blocks.stonebrick && metadata == 0 ->
            Blocks.stonebrick to MOSSY_STONE_BRICK_METADATA
        else -> null
    }

internal fun World.mixWithBarrelFluid(fluid: Fluid, x: Int, y: Int, z: Int): Block? {
    val above = getBlock(x, y, z)
    val additive = fluidInBlock(above)
    val product =
        when {
            fluid.name == WITCH_WATER_NAME && additive === FluidRegistry.LAVA -> Blocks.netherrack
            fluid === FluidRegistry.LAVA && additive?.name == WITCH_WATER_NAME ->
                GameRegistry.findBlock("etfuturum", "blackstone")
            else -> return mixWithFluidAbove(fluid, above, waterAndLava = Blocks.stone)
        }
    return product?.takeIf { getBlockMetadata(x, y, z) == 0 && setBlockToAir(x, y, z) }
}

internal fun mixWithFluidAbove(
    fluid: Fluid,
    above: Block,
    waterAndLava: Block = Blocks.cobblestone,
): Block? {
    val aboveFluid = fluidInBlock(above)
    return when {
        fluid === FluidRegistry.WATER && aboveFluid === FluidRegistry.LAVA -> waterAndLava
        fluid === FluidRegistry.LAVA && aboveFluid === FluidRegistry.WATER -> Blocks.obsidian
        else -> null
    }
}

private fun fluidInBlock(block: Block): Fluid? =
    when (block) {
        Blocks.water,
        Blocks.flowing_water -> FluidRegistry.WATER
        Blocks.lava,
        Blocks.flowing_lava -> FluidRegistry.LAVA
        else -> (block as? IFluidBlock)?.fluid
    }

internal fun World.witchWaterBrewRate(x: Int, y: Int, z: Int): Int {
    var nearbyMycelium = 0
    for (nearX in x - 2..x + 2) {
        for (nearZ in z - 2..z + 2) {
            if (!blockExists(nearX, y, nearZ)) continue
            if (getBlock(nearX, y - 1, nearZ) == Blocks.mycelium) nearbyMycelium++
            if (getBlock(nearX, y, nearZ) == Blocks.mycelium) nearbyMycelium++
        }
    }
    if (nearbyMycelium > 0 && rand.nextDouble() < WITCH_WATER_MUSHROOM_CHANCE) {
        growBarrelMushroom(x, y, z)
    }
    return nearbyMycelium
}

internal fun World.spawnBarrelReactionMobs(
    x: Int,
    y: Int,
    z: Int,
    spawn: BarrelReactions.Mob,
) {
    if (difficultySetting == EnumDifficulty.PEACEFUL) return
    repeat(REACTION_MOB_SPAWN_ATTEMPTS) {
        val mob = EntityList.createEntityByName(spawn.name, this) as? EntityLiving ?: return
        if (mob is EntitySlime) {
            val tag = NBTTagCompound().also(mob::writeEntityToNBT)
            tag.setInteger("Size", 0)
            mob.readEntityFromNBT(tag)
            mob.health = mob.maxHealth
        }

        fun offset(
            base: Int,
            center: Double,
        ): Int =
            MathHelper.floor_double(
                base + (rand.nextDouble() - rand.nextDouble()) * REACTION_MOB_SPAWN_RADIUS + center
            )

        val spawnX = offset(x, 0.5)
        val spawnY = offset(y, 0.0)
        val spawnZ = offset(z, 0.5)
        if (spawnY !in 0..<height || !blockExists(spawnX, spawnY, spawnZ)) return@repeat
        mob.setPosition(spawnX.toDouble(), spawnY.toDouble(), spawnZ.toDouble())
        if (getCollidingBoundingBoxes(mob, mob.boundingBox).isEmpty() && spawnEntityInWorld(mob)) {
            playAuxSFX(MOB_SPAWNER_PARTICLES_EVENT, x, y, z, 0)
            mob.spawnExplosionParticle()
            if (spawn.singleSpawn) return
        }
    }
}

internal fun World.spawnBarrelDoll(
    x: Int,
    y: Int,
    z: Int,
    doll: SummoningDoll,
): Boolean {
    val mob = EntityList.createEntityByName(doll.entityName, this) as? EntityLiving ?: return false
    mob.setLocationAndAngles(x + 0.5, y + 1.0, z + 0.5, rand.nextFloat() * 360f, 0f)
    val collisionFree =
        getCollidingBoundingBoxes(mob, mob.boundingBox).isEmpty() &&
            checkNoEntityCollision(mob.boundingBox)
    return collisionFree && !isAnyLiquid(mob.boundingBox) && spawnEntityInWorld(mob)
}

internal fun World.growBarrelMushroom(
    x: Int,
    y: Int,
    z: Int,
) {
    for (targetX in x - 1..x + 1) {
        for (targetZ in z - 1..z + 1) {
            val canGrow =
                blockExists(targetX, y, targetZ) &&
                    getBlock(targetX, y - 1, targetZ) == Blocks.mycelium &&
                    isAirBlock(targetX, y, targetZ)
            if (!canGrow) continue
            val mushroom = if (rand.nextBoolean()) Blocks.brown_mushroom else Blocks.red_mushroom
            setBlock(targetX, y, targetZ, mushroom)
            return
        }
    }
}
