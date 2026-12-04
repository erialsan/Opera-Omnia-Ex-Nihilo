package ooen.fundamentum

import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.entity.passive.EntityCow
import net.minecraft.entity.passive.EntityMooshroom
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.util.MathHelper
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.event.entity.living.LivingEvent.LivingUpdateEvent
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack

internal const val MILK_FLUID_NAME = "milk"
private const val MILK_INTERVAL = 20
private const val MILK_PER_INTERVAL = 10

internal object BarrelMilking {
    private val fallbackMilk = Fluid(MILK_FLUID_NAME).setUnlocalizedName("ooen.milk")

    fun registerFluid() {
        FluidRegistry.registerFluid(fallbackMilk)
    }

    fun registerBucket() {
        val milk = FluidRegistry.getFluid(MILK_FLUID_NAME) ?: return
        FluidContainerRegistry.registerFluidContainer(
            milk,
            ItemStack(Items.milk_bucket),
            ItemStack(Items.bucket),
        )
    }

    @SideOnly(Side.CLIENT)
    fun registerIcons(register: IIconRegister) {
        fallbackMilk.setIcons(register.registerIcon("minecraft:snow"))
    }

    @SubscribeEvent
    fun collect(event: LivingUpdateEvent) {
        val cow = event.entityLiving as? EntityCow ?: return
        if (!cow.isEntityAlive || cow.isChild || cow is EntityMooshroom) return
        val world = cow.worldObj
        if (world.isRemote || !cow.onGround || cow.ticksExisted % MILK_INTERVAL != 0) return
        val barrel = barrelUnder(cow) ?: return
        FluidRegistry.getFluid(MILK_FLUID_NAME)?.let { milk ->
            barrel.fill(ForgeDirection.UP, FluidStack(milk, MILK_PER_INTERVAL), true)
        }
    }

    private fun barrelUnder(cow: EntityCow): BarrelContents? {
        val world = cow.worldObj
        val x = MathHelper.floor_double(cow.posX)
        val y = MathHelper.floor_double(Math.nextDown(cow.boundingBox.minY))
        val z = MathHelper.floor_double(cow.posZ)
        if (y !in 0 until world.height || !world.blockExists(x, y, z)) return null
        return world.getTileEntity(x, y, z) as? BarrelContents
    }
}
