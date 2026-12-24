package ooen.vessel

import com.gtnewhorizon.gtnhlib.blockpos.IBlockPos
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.IFluidHandler
import ooen.core.isAirBlock
import ooen.core.setBlock

private const val RAIN_COLLECTION_INTERVAL = 20L
private const val RAIN_WATER_PER_INTERVAL = 20

internal fun ItemStack.isEmptyBucket(): Boolean =
    item === Items.bucket || (item as? EmptyBucketItem)?.isEmpty == true

internal fun World.placeBucketLiquid(
    pos: IBlockPos,
    target: Block,
    liquid: Block,
): Boolean {
    if (!isRemote && !target.material.isLiquid && !isAirBlock(pos)) {
        func_147480_a(pos.x, pos.y, pos.z, true)
    }
    return setBlock(pos, liquid, 0, 3)
}

internal fun EntityPlayer.exchangeBucket(
    held: ItemStack,
    result: Item,
) = exchangeBucket(held, ItemStack(result))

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

internal fun collectRainWater(
    tank: IFluidHandler,
    world: World,
    pos: IBlockPos,
) {
    if (world.totalWorldTime % RAIN_COLLECTION_INTERVAL != 0L || !world.isRaining) return
    if (
        world.provider.canDoRainSnowIce(world.getChunkFromBlockCoords(pos.x, pos.z)) &&
            world.canLightningStrikeAt(pos.x, pos.y + 1, pos.z)
    ) {
        tank.fill(ForgeDirection.UP, FluidStack(FluidRegistry.WATER, RAIN_WATER_PER_INTERVAL), true)
    }
}
