package ooen

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.entity.monster.EntityWitch
import net.minecraft.entity.passive.EntityHorse
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.event.entity.living.LivingEvent.LivingUpdateEvent
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.cribrum.SieveRecipes
import ooen.cribrum.hasWaterSource
import ooen.fundamentum.BarrelContents
import ooen.fundamentum.BarrelMilking
import ooen.transmutatio.SaltBottle
import ooen.transmutatio.WitchWaterContact
import ooen.vessel.BRINE_FLUID_NAME
import ooen.vessel.WITCH_WATER_NAME

internal fun checkFabricaeFeatures() {
    checkFabricaeBarrels()
    val world = FeatureTestWorld()
    val waterPos = BlockPos(0, 65, 0)
    check(!world.hasWaterSource(waterPos))
    check(world.setBlock(0, 65, 0, Blocks.water))
    check(world.hasWaterSource(waterPos))

    SieveRecipes.load()
    val sandDrops = SieveRecipes.dropsFor(SieveRecipes.Input(Blocks.sand))
    check(
        sandDrops.any { it.requiresWater && it.outputs.any { stack -> stack.item === Items.reeds } }
    )

    WitchWaterContact.load()
    val horse = EntityHorse(world)
    WitchWaterContact.apply(world, horse)
    check(horse.isDead && (world.spawned.single() as EntityHorse).horseType == 4)
}

private fun checkFabricaeBarrels() {
    val world = FeatureTestWorld()
    val barrel = requireNotNull(GameRegistry.findBlock("ooen_transmutatio", "glass_barrel"))
    check(world.setBlock(0, 64, 0, barrel))
    val contents = world.getTileEntity(0, 64, 0) as BarrelContents
    val player = processingTestPlayer(world)
    val enchanted = ItemStack(barrel).apply { addEnchantment(Enchantment.efficiency, 2) }
    barrel.onBlockPlacedBy(world, 0, 64, 0, player, enchanted)
    val reload = BarrelContents().apply { readFromNBT(NBTTagCompound().also(contents::writeToNBT)) }
    check(reload.efficiencyMultiplier == 3)
    val drop = barrel.getDrops(world, 0, 64, 0, 0, 0).single()
    check(EnchantmentHelper.getEnchantmentLevel(Enchantment.efficiency.effectId, drop) == 2)

    check(contents.process(ItemStack(Blocks.web)))
    check(!contents.accepts(ItemStack(Items.apple)))
    check(contents.process(ItemStack(Blocks.web)))
    repeat(67) { contents.updateEntity() }
    check(contents.decrStackSize(1, 1)?.item === Item.getItemFromBlock(Blocks.wool))

    val water = FluidStack(FluidRegistry.WATER, 1000)
    check(contents.fill(ForgeDirection.UP, water, true) == 1000)
    player.inventory.setInventorySlotContents(0, ItemStack(SaltBottle))
    check(barrel.onBlockActivated(world, 0, 64, 0, player, 1, 0.5f, 0.5f, 0.5f))
    check(player.currentEquippedItem.item === Items.glass_bottle)
    check(contents.liquid?.getFluid()?.name == BRINE_FLUID_NAME)
    check(contents.process(ItemStack(Blocks.wool, 1, 14)))
    check(contents.decrStackSize(1, 1)?.item === Item.getItemFromBlock(Blocks.sponge))

    val witch =
        EntityWitch(world).apply {
            setPosition(0.5, 65.0, 0.5)
            onGround = true
            ticksExisted = 20
        }
    BarrelMilking.collect(LivingUpdateEvent(witch))
    check(contents.liquid?.getFluid()?.name == WITCH_WATER_NAME)
}
