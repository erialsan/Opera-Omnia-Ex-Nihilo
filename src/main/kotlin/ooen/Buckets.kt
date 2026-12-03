package ooen

import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import ooen.transmutatio.PorcelainBucket

internal fun ItemStack.isEmptyBucket(): Boolean =
    item === Items.bucket || (item as? PorcelainBucket)?.isEmpty == true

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
        if (
            remainder == null ||
                inventory.mainInventory.any {
                    it != null &&
                        it.isItemEqual(remainder) &&
                        ItemStack.areItemStackTagsEqual(it, remainder)
                }
        )
            return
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
