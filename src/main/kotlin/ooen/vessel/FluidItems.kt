package ooen.vessel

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

internal interface EmptyBucketItem {
    val isEmpty: Boolean
}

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
    ) {
        return false
    }
    if (!worldObj.isRemote) {
        moveContainerFluid(held, tank, side)?.let { (result, intoTank) ->
            if (!intoTank || !capabilities.isCreativeMode) exchangeBucket(held, result)
        }
    }
    return true
}

internal data class FluidItemResult(
    val stack: ItemStack,
    val intoTank: Boolean,
)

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
        }
    return transfer?.let { (fluid, result, intoTank) ->
        val moved =
            if (intoTank) tank.fill(side, fluid, true) else tank.drain(side, fluid, true)?.amount
        FluidItemResult(result, intoTank).takeIf { moved == fluid.amount }
    }
}

private data class Transfer(
    val fluid: FluidStack,
    val result: ItemStack,
    val intoTank: Boolean,
)

private fun mutableTransfer(
    single: ItemStack,
    container: IFluidContainerItem,
    tank: IFluidHandler,
    side: ForgeDirection,
): Transfer? {
    val fluid = container.getFluid(single)
    val accepted = fluid?.let { tank.fill(side, it, false) } ?: 0
    return if (fluid != null && accepted > 0) {
        container
            .drain(single, accepted, true)
            ?.takeIf { it.amount in 1..accepted && it.isFluidEqual(fluid) }
            ?.let { Transfer(it, single, intoTank = true) }
    } else {
        val available = tank.drain(side, Int.MAX_VALUE, false) ?: return null
        val filled = container.fill(single, available.copy(), true)
        if (filled in 1..available.amount) {
            available.amount = filled
            Transfer(available, single, intoTank = false)
        } else {
            null
        }
    }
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
    val fluid = FluidContainerRegistry.getFluidForFilledItem(single)
    return if (fluid != null) {
        FluidContainerRegistry.drainFluidContainer(single)?.let { deposit(fluid, it, tank, side) }
    } else {
        fillRegisteredContainer(single, tank, side)
    }
}

private fun fillRegisteredContainer(
    single: ItemStack,
    tank: IFluidHandler,
    side: ForgeDirection,
): Transfer? {
    val available = tank.drain(side, Int.MAX_VALUE, false) ?: return null
    return if (single.item === Items.glass_bottle && available.getFluid() === FluidRegistry.WATER) {
        if (available.tag == null && available.amount >= WATER_BOTTLE_VOLUME) {
            available.amount = WATER_BOTTLE_VOLUME
            Transfer(available, ItemStack(Items.potionitem), intoTank = false)
        } else {
            null
        }
    } else {
        FluidContainerRegistry.fillFluidContainer(available, single)?.let { result ->
            FluidContainerRegistry.getFluidForFilledItem(result)
                ?.takeIf(available::containsFluid)
                ?.let {
                    Transfer(it, result, intoTank = false)
                }
        }
    }
}

private fun deposit(
    fluid: FluidStack,
    empty: ItemStack,
    tank: IFluidHandler,
    side: ForgeDirection,
): Transfer? =
    Transfer(fluid, empty, intoTank = true).takeIf { tank.fill(side, fluid, false) == fluid.amount }
