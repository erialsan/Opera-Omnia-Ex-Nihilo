package ooen.vessel

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.util.MovingObjectPosition.MovingObjectType
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.event.entity.player.FillBucketEvent
import net.minecraftforge.fluids.*
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import ooen.core.blockExists
import ooen.core.getBlock
import ooen.core.getBlockMetadata
import ooen.core.isAirBlock
import ooen.core.setBlock

private const val WATER_BOTTLE_VOLUME = BUCKET_VOLUME / 4

internal fun ItemStack.isEmptyBucket(): Boolean =
    item === Items.bucket ||
        (item !== Items.glass_bottle && FluidContainerRegistry.isEmptyContainer(this))

internal data class FluidPickup(
    val block: Block,
    val fluid: Fluid,
    val filled: ItemStack,
)

internal fun tryPickupFluidBucket(
    event: FillBucketEvent,
    filledFor: (Block, Fluid) -> ItemStack?,
): FluidPickup? {
    val hit = event.target?.takeIf { it.typeOfHit == MovingObjectType.BLOCK } ?: return null
    val world = event.world
    val player = event.entityPlayer
    val x = hit.blockX
    val y = hit.blockY
    val z = hit.blockZ
    val canEdit =
        world.canMineBlock(player, x, y, z) &&
            player.canPlayerEdit(x, y, z, hit.sideHit, event.current)
    val block = if (canEdit) world.getBlock(x, y, z) else return null
    val drainable =
        if (block is IFluidBlock) {
            block.canDrain(world, x, y, z)
        } else {
            world.getBlockMetadata(x, y, z) == 0
        }
    val fluid = if (drainable) fluidInBlock(block) else null
    val filled = fluid?.let { filledFor(block, it) }
    return if (fluid != null && filled != null) {
        val removed =
            world.isRemote || player.capabilities.isCreativeMode || world.setBlockToAir(x, y, z)
        if (removed) FluidPickup(block, fluid, filled) else null
    } else {
        null
    }
}

internal fun World.tryPlaceFluidBlock(
    x: Int,
    y: Int,
    z: Int,
    liquid: Block,
    breakNonSolid: Boolean,
): Boolean {
    val pos = BlockPos(x, y, z)
    if (pos.y !in 0..<height || !blockExists(pos)) return false
    val target = getBlock(pos)
    val blocked =
        if (breakNonSolid) {
            target.material.isSolid ||
                (target.material === liquid.material && getBlockMetadata(pos) == 0)
        } else {
            (target === liquid && getBlockMetadata(pos) == 0) ||
                (!target.material.isLiquid && !target.isReplaceable(this, pos.x, pos.y, pos.z))
        }
    return if (blocked) {
        false
    } else {
        if (!isRemote && !target.material.isLiquid && !isAirBlock(pos)) {
            func_147480_a(pos.x, pos.y, pos.z, true)
        }
        setBlock(pos, liquid, 0, 3)
    }
}

internal fun EntityPlayer.exchangeBucket(
    held: ItemStack,
    output: ItemStack,
) {
    val remainder = output.takeIf { it.stackSize > 0 }
    if (capabilities.isCreativeMode) {
        val alreadyOwned =
            remainder != null &&
                inventory.mainInventory.any {
                    it?.isItemEqual(remainder) == true &&
                        ItemStack.areItemStackTagsEqual(it, remainder)
                }
        if (alreadyOwned) return
    } else {
        held.stackSize--
        if (held.stackSize == 0) {
            inventory.setInventorySlotContents(inventory.currentItem, remainder)
            return
        }
    }
    if (remainder != null) {
        val before = remainder.stackSize
        inventory.addItemStackToInventory(remainder)
        if (remainder.stackSize != before) openContainer?.detectAndSendChanges()
        if (remainder.stackSize > 0) dropPlayerItemWithRandomChoice(remainder, false)
    }
}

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
        moveContainerFluid(held, tank, side)?.let { (result, fluid, intoTank) ->
            if (!intoTank || !capabilities.isCreativeMode) exchangeBucket(held, result)
            if (!intoTank) (tank as? ProcessingInventory)?.onFluidDrained(this, fluid)
        }
    }
    return true
}

internal data class FluidItemResult(
    val stack: ItemStack,
    val fluid: Fluid,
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
        FluidItemResult(result, fluid.getFluid(), intoTank).takeIf { moved == fluid.amount }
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
        tank.drain(side, Int.MAX_VALUE, false)?.let { available ->
            val filled = container.fill(single, available.copy(), true)
            if (filled in 1..available.amount) {
                available.amount = filled
                Transfer(available, single, intoTank = false)
            } else {
                null
            }
        }
    }
}

private fun registeredTransfer(
    single: ItemStack,
    tank: IFluidHandler,
    side: ForgeDirection,
): Transfer? {
    fun deposit(
        fluid: FluidStack,
        empty: ItemStack,
    ): Transfer? =
        Transfer(fluid, empty, intoTank = true).takeIf {
            tank.fill(side, fluid, false) == fluid.amount
        }

    val filledFluid = FluidContainerRegistry.getFluidForFilledItem(single)
    return when {
        single.item === Items.potionitem && single.itemDamage == 0 -> {
            deposit(
                FluidStack(FluidRegistry.WATER, WATER_BOTTLE_VOLUME),
                ItemStack(Items.glass_bottle),
            )
        }

        filledFluid != null -> {
            FluidContainerRegistry.drainFluidContainer(single)?.let { deposit(filledFluid, it) }
        }

        else -> {
            fillRegisteredContainer(single, tank, side)
        }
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
                ?.let { Transfer(it, result, intoTank = false) }
        }
    }
}
