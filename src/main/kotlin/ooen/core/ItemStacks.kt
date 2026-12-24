package ooen.core

import com.gtnewhorizon.gtnhlib.blockpos.IBlockPos
import com.gtnewhorizon.gtnhlib.util.ItemUtil
import com.gtnewhorizon.gtnhlib.util.data.ItemId
import net.minecraft.entity.item.EntityItem
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraftforge.common.util.FakePlayer
import net.minecraftforge.oredict.OreDictionary

private const val DROP_HEIGHT_ABOVE_BLOCK = 1.25
private const val DROP_PICKUP_DELAY_TICKS = 10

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
    pos: IBlockPos,
    stack: ItemStack,
): ItemStack? {
    if (stack.stackSize <= 0) return null
    if (world.isRemote || world.restoringBlockSnapshots) return stack
    val remaining = stack.copy()
    val automated = this is FakePlayer
    // Automation uses the world drop, and creative insertion can discard an unaccepted stack.
    if (!automated && !capabilities.isCreativeMode) {
        val before = remaining.stackSize
        inventory.addItemStackToInventory(remaining)
        if (remaining.stackSize != before) {
            // Send changed slots before the block-use handler suppresses slot packets.
            openContainer?.detectAndSendChanges()
        }
    }
    if (remaining.stackSize <= 0) return null

    val drop =
        EntityItem(world, pos.x + 0.5, pos.y + DROP_HEIGHT_ABOVE_BLOCK, pos.z + 0.5, remaining)
    if (!automated && world.getCollidingBoundingBoxes(drop, drop.boundingBox).isNotEmpty()) {
        drop.setPosition(posX, boundingBox.minY + drop.yOffset, posZ)
    }
    drop.motionX = 0.0
    drop.motionY = 0.0
    drop.motionZ = 0.0
    drop.delayBeforeCanPickup = DROP_PICKUP_DELAY_TICKS
    return if (world.spawnEntityInWorld(drop)) null else remaining
}

internal fun concreteOreStacks(key: String): Sequence<ItemStack> =
    OreDictionary.getOres(key, false).asSequence().filterNot(ItemUtil::isStackInvalid).filter {
        it.itemDamage != OreDictionary.WILDCARD_VALUE
    }

internal fun netheriteIngots(): List<ItemStack> =
    sequenceOf("ingotNetherite", "NetheriteIngot")
        .flatMap(::concreteOreStacks)
        .distinctBy { ItemId.createNoCopy(it.item, it.itemDamage, null) }
        .toList()
