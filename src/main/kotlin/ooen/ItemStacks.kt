package ooen

import net.minecraft.entity.item.EntityItem
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraftforge.common.util.FakePlayer

internal fun MutableList<ItemStack>.addStackCopies(
    stack: ItemStack,
    quantity: Int,
) {
    val limit = stack.maxStackSize.coerceAtLeast(1)
    var remaining = quantity
    while (remaining > 0) {
        val count = minOf(remaining, limit)
        add(stack.copy().apply { stackSize = count })
        remaining -= count
    }
}

internal fun EntityPlayer.collectBlockOutput(
    world: World,
    x: Int,
    y: Int,
    z: Int,
    stack: ItemStack,
) {
    if (world.isRemote || world.restoringBlockSnapshots || stack.stackSize <= 0) return
    val automated = this is FakePlayer
    // Automation uses the world drop, and creative insertion can discard an unaccepted stack.
    if (!automated && !capabilities.isCreativeMode) inventory.addItemStackToInventory(stack)
    if (stack.stackSize <= 0) return

    val drop = EntityItem(world, x + 0.5, y + 1.25, z + 0.5, stack)
    if (!automated && world.getCollidingBoundingBoxes(drop, drop.boundingBox).isNotEmpty()) {
        drop.setPosition(posX, boundingBox.minY + drop.yOffset, posZ)
    }
    drop.motionX = 0.0
    drop.motionY = 0.0
    drop.motionZ = 0.0
    drop.delayBeforeCanPickup = 10
    world.spawnEntityInWorld(drop)
}
