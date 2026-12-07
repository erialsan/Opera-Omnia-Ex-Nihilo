package ooen

import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.world.World

internal interface EmptyBucketItem {
    val isEmpty: Boolean
}

internal fun ItemStack.isEmptyBucket(): Boolean =
    item === Items.bucket || (item as? EmptyBucketItem)?.isEmpty == true

internal fun World.placeBucketLiquid(
    x: Int,
    y: Int,
    z: Int,
    target: Block,
    liquid: Block,
): Boolean {
    if (!isRemote && !target.material.isLiquid && !isAirBlock(x, y, z)) {
        func_147480_a(x, y, z, true)
    }
    return setBlock(x, y, z, liquid, 0, 3)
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
    if (remainder != null && !inventory.addItemStackToInventory(remainder)) {
        dropPlayerItemWithRandomChoice(remainder, false)
    }
}
