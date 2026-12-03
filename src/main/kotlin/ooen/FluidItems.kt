package ooen

import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.IFluidContainerItem
import net.minecraftforge.fluids.IFluidHandler

private const val WATER_BOTTLE_VOLUME = BUCKET_VOLUME / 4

internal fun EntityPlayer.useFluidContainer(
    held: ItemStack,
    tank: IFluidHandler,
    side: ForgeDirection,
): Boolean {
    if (
        held.item !is IFluidContainerItem &&
            held.item !== Items.glass_bottle &&
            !FluidContainerRegistry.isContainer(held)
    )
        return false
    if (!worldObj.isRemote) {
        moveContainerFluid(held, tank, side)?.let { (result, intoTank) ->
            if (!intoTank || !capabilities.isCreativeMode) exchangeBucket(held, result)
        }
    }
    return true
}

internal data class FluidItemResult(val stack: ItemStack, val intoTank: Boolean)

internal fun moveContainerFluid(
    held: ItemStack,
    tank: IFluidHandler,
    side: ForgeDirection,
): FluidItemResult? {
    val single = held.copy().apply { stackSize = 1 }
    if (single.item === Items.potionitem && single.hasTagCompound()) return null
    val mutable = single.item as? IFluidContainerItem
    val transfer =
        if (mutable != null && mutable.getCapacity(single) > 0) {
            mutableTransfer(single, mutable, tank, side)
        } else {
            registeredTransfer(single, tank, side)
        } ?: return null

    val (fluid, result, intoTank) = transfer
    val moved =
        if (intoTank) tank.fill(side, fluid, true) else tank.drain(side, fluid, true)?.amount
    return FluidItemResult(result, intoTank).takeIf { moved == fluid.amount }
}

private data class Transfer(val fluid: FluidStack, val result: ItemStack, val intoTank: Boolean)

private fun mutableTransfer(
    single: ItemStack,
    container: IFluidContainerItem,
    tank: IFluidHandler,
    side: ForgeDirection,
): Transfer? {
    container.getFluid(single)?.let { fluid ->
        val accepted = tank.fill(side, fluid, false)
        if (accepted > 0) {
            val drained = container.drain(single, accepted, true) ?: return null
            if (drained.amount !in 1..accepted || !drained.isFluidEqual(fluid)) return null
            return Transfer(drained, single, intoTank = true)
        }
    }

    val available = tank.drain(side, Int.MAX_VALUE, false) ?: return null
    val filled = container.fill(single, available.copy(), true)
    if (filled !in 1..available.amount) return null
    available.amount = filled
    return Transfer(available, single, intoTank = false)
}

private fun registeredTransfer(
    single: ItemStack,
    tank: IFluidHandler,
    side: ForgeDirection,
): Transfer? {
    if (single.item === Items.potionitem && single.itemDamage == 0) {
        return deposit(
            FluidStack(FluidRegistry.WATER, WATER_BOTTLE_VOLUME),
            ItemStack(Items.glass_bottle),
            tank,
            side,
        )
    }
    FluidContainerRegistry.getFluidForFilledItem(single)?.let { fluid ->
        val empty = FluidContainerRegistry.drainFluidContainer(single) ?: return null
        return deposit(fluid, empty, tank, side)
    }

    val available = tank.drain(side, Int.MAX_VALUE, false) ?: return null
    if (single.item === Items.glass_bottle && available.getFluid() === FluidRegistry.WATER) {
        if (available.tag != null || available.amount < WATER_BOTTLE_VOLUME) return null
        available.amount = WATER_BOTTLE_VOLUME
        return Transfer(available, ItemStack(Items.potionitem), intoTank = false)
    }
    val result = FluidContainerRegistry.fillFluidContainer(available, single) ?: return null
    val fluid = FluidContainerRegistry.getFluidForFilledItem(result) ?: return null
    return Transfer(fluid, result, intoTank = false).takeIf { available.containsFluid(fluid) }
}

private fun deposit(
    fluid: FluidStack,
    empty: ItemStack,
    tank: IFluidHandler,
    side: ForgeDirection,
): Transfer? =
    Transfer(fluid, empty, intoTank = true).takeIf { tank.fill(side, fluid, false) == fluid.amount }
