package ooen.fundamentum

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
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.IFluidBlock

private const val REACTION_MOB_SPAWN_ATTEMPTS = 4
private const val REACTION_MOB_SPAWN_RADIUS = 4
private const val MOB_SPAWNER_PARTICLES_EVENT = 2004
private const val WITCH_WATER_MUSHROOM_CHANCE = 0.005

internal fun mixWithFluidAbove(fluid: Fluid, above: Block): Block? {
    val aboveFluid =
        when (above) {
            Blocks.water,
            Blocks.flowing_water -> FluidRegistry.WATER
            Blocks.lava,
            Blocks.flowing_lava -> FluidRegistry.LAVA
            else -> (above as? IFluidBlock)?.fluid
        }
    return when {
        fluid === FluidRegistry.WATER && aboveFluid === FluidRegistry.LAVA -> Blocks.cobblestone
        fluid === FluidRegistry.LAVA && aboveFluid === FluidRegistry.WATER -> Blocks.obsidian
        else -> null
    }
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
    name: String,
) {
    if (difficultySetting == EnumDifficulty.PEACEFUL) return
    repeat(REACTION_MOB_SPAWN_ATTEMPTS) {
        val mob = EntityList.createEntityByName(name, this) as? EntityLiving ?: return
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
