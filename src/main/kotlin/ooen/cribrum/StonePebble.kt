package ooen.cribrum

import cpw.mods.fml.client.registry.RenderingRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.renderer.entity.RenderSnowball
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.monster.EntitySilverfish
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.entity.projectile.EntityThrowable
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.DamageSource
import net.minecraft.util.MovingObjectPosition
import net.minecraft.world.EnumDifficulty
import net.minecraft.world.World

private const val SILVERFISH_RARITY = 64

internal class StonePebble : Item() {
    override fun onItemRightClick(
        stack: ItemStack,
        world: World,
        player: EntityPlayer,
    ): ItemStack {
        if (!world.isRemote && world.spawnEntityInWorld(ThrownPebble(world, player))) {
            if (!player.capabilities.isCreativeMode) stack.stackSize--
            world.playSoundAtEntity(player, "random.bow", 0.5f, 1f)
        }
        return stack
    }

    @SideOnly(Side.CLIENT)
    fun registerRenderer() {
        RenderingRegistry.registerEntityRenderingHandler(
            ThrownPebble::class.java,
            RenderSnowball(this),
        )
    }
}

internal class ThrownPebble : EntityThrowable {
    constructor(world: World) : super(world)

    constructor(world: World, thrower: EntityLivingBase) : super(world, thrower)

    override fun onImpact(hit: MovingObjectPosition) {
        if (worldObj.isRemote) return
        hit.entityHit?.attackEntityFrom(DamageSource.causeThrownDamage(this, thrower), 0.5f)
        worldObj.playSoundAtEntity(this, "dig.stone", 0.5f, 1f)
        if (
            worldObj.difficultySetting != EnumDifficulty.PEACEFUL &&
                rand.nextInt(SILVERFISH_RARITY) == 0
        ) {
            val silverfish = EntitySilverfish(worldObj)
            silverfish.setPosition(hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord)
            if (worldObj.getCollidingBoundingBoxes(silverfish, silverfish.boundingBox).isEmpty()) {
                worldObj.spawnEntityInWorld(silverfish)
            }
        }
        setDead()
    }
}
