package ooen.transmutatio

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.entity.Entity
import net.minecraft.entity.EntityLivingBase
import net.minecraft.item.ItemBucket
import net.minecraft.world.World
import net.minecraftforge.fluids.BlockFluidClassic
import net.minecraftforge.fluids.Fluid

internal class WitchWaterBlock(private val liquid: Fluid) :
    BlockFluidClassic(liquid, Material.water) {
    init {
        setBlockName("ooen.witch_water")
        setHardness(100f)
        setLightOpacity(3)
    }

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) {
        blockIcon = register.registerIcon("ooen_transmutatio:witch_water_still")
        liquid.setIcons(blockIcon)
    }

    override fun onEntityCollidedWithBlock(world: World, x: Int, y: Int, z: Int, entity: Entity) {
        if (world.isRemote || entity !is EntityLivingBase || !entity.isEntityAlive) return
        if (
            entity.boundingBox.minY >= y + getFilledPercentage(world, x, y, z) &&
                world.getBlock(x, y + 1, z) !== this
        ) {
            return
        }
        WitchWaterContact.apply(world, entity)
    }
}

internal class WitchWaterBucket(private val liquid: WitchWaterBlock) : ItemBucket(liquid) {
    @SideOnly(Side.CLIENT)
    override fun registerIcons(register: IIconRegister) {
        itemIcon = registerWitchWaterBucketIcon(register, iconString)
    }

    override fun tryPlaceContainedLiquid(world: World, x: Int, y: Int, z: Int): Boolean {
        if (y !in 0 until world.height || !world.blockExists(x, y, z)) return false
        val target = world.getBlock(x, y, z)
        if (target === liquid && world.getBlockMetadata(x, y, z) == 0) return false
        if (!target.material.isLiquid && !target.isReplaceable(world, x, y, z)) return false
        if (!world.isRemote && !target.material.isLiquid && !world.isAirBlock(x, y, z)) {
            world.func_147480_a(x, y, z, true)
        }
        return world.setBlock(x, y, z, liquid, 0, 3)
    }
}
