package ooen

import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack

internal fun EntityPlayer.exchangeBucket(
    held: ItemStack,
    result: Item,
) = exchangeBucket(held, ItemStack(result))

internal fun EntityPlayer.exchangeBucket(
    held: ItemStack,
    output: ItemStack,
) {
    if (capabilities.isCreativeMode) {
        if (inventory.mainInventory.any { it != null && it.isItemEqual(output) }) return
    } else {
        held.stackSize--
        if (held.stackSize == 0) {
            inventory.setInventorySlotContents(inventory.currentItem, output)
            return
        }
    }
    if (!inventory.addItemStackToInventory(output)) dropPlayerItemWithRandomChoice(output, false)
}
