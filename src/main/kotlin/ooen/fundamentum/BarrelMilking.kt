package ooen.fundamentum

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import kotlin.math.nextDown
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.enchantment.Enchantment
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.monster.EntityWitch
import net.minecraft.entity.passive.EntityCow
import net.minecraft.entity.passive.EntityMooshroom
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.util.DamageSource
import net.minecraft.util.MathHelper
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.event.entity.living.LivingEvent.LivingUpdateEvent
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.core.blockExists
import ooen.core.getTileEntity
import ooen.vessel.BLOOD_FLUID_NAME
import ooen.vessel.WITCH_WATER_NAME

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
        if (!FundamentumConfig.barrel.enableMilking) return
        val entity = event.entityLiving
        val world = entity.worldObj
        val ready =
            entity.isEntityAlive && entity.onGround && entity.ticksExisted % MILK_INTERVAL == 0
        val barrel = if (!world.isRemote && ready) barrelUnder(entity) else null
        if (barrel == null) return
        if (!bleed(entity, barrel)) {
            milkFluid(entity)?.let { fluid ->
                barrel.fill(ForgeDirection.UP, FluidStack(fluid, MILK_PER_INTERVAL), true)
            }
        }
    }

    private fun milkFluid(entity: EntityLivingBase): Fluid? =
        when (entity) {
            is EntityMooshroom -> null
            is EntityCow -> FluidRegistry.getFluid(MILK_FLUID_NAME).takeUnless { entity.isChild }
            is EntityWitch -> FluidRegistry.getFluid(WITCH_WATER_NAME)
            else -> null
        }

    private fun bleed(
        entity: EntityLivingBase,
        barrel: BarrelContents,
    ): Boolean {
        val level = barrel.level(Enchantment.thorns)
        val blood = FluidRegistry.getFluid(BLOOD_FLUID_NAME)?.takeIf { level > 0 } ?: return false
        val amount =
            (FluidContainerRegistry.BUCKET_VOLUME * level / entity.maxHealth)
                .toInt()
                .coerceIn(1, FluidContainerRegistry.BUCKET_VOLUME)
        val sample = FluidStack(blood, amount)
        val successful =
            barrel.fill(ForgeDirection.UP, sample, false) > 0 &&
                entity.attackEntityFrom(DamageSource.cactus, level / 2f)
        if (successful) barrel.fill(ForgeDirection.UP, sample, true)
        return successful
    }

    private fun barrelUnder(cow: EntityLivingBase): BarrelContents? {
        val world = cow.worldObj
        val pos =
            BlockPos(
                MathHelper.floor_double(cow.posX),
                MathHelper.floor_double(cow.boundingBox.minY.nextDown()),
                MathHelper.floor_double(cow.posZ),
            )
        if (pos.y !in 0..<world.height || !world.blockExists(pos)) return null
        return world.getTileEntity(pos) as? BarrelContents
    }
}
