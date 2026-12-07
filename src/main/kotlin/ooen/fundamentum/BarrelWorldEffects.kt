package ooen.fundamentum

import net.minecraft.entity.EntityList
import net.minecraft.entity.EntityLiving
import net.minecraft.world.World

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
