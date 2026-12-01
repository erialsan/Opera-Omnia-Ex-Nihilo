package ooen

import net.minecraft.entity.player.EntityPlayer
import net.minecraft.inventory.ISidedInventory
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity

internal abstract class ProcessingInventory(
    private val inventoryName: String,
    size: Int,
) : TileEntity(), ISidedInventory {
    private val stacks = arrayOfNulls<ItemStack>(size)

    override fun getSizeInventory(): Int = stacks.size

    override fun getInventoryName(): String = inventoryName

    override fun getInventoryStackLimit(): Int = 64

    override fun hasCustomInventoryName(): Boolean = false

    override fun openInventory() {}

    override fun closeInventory() {}

    override fun isUseableByPlayer(player: EntityPlayer): Boolean =
        player.worldObj === worldObj &&
            worldObj.getTileEntity(xCoord, yCoord, zCoord) === this &&
            player.getDistanceSq(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5) <= 64.0

    override fun getStackInSlot(slot: Int): ItemStack? = stacks.getOrNull(slot)

    override fun setInventorySlotContents(
        slot: Int,
        stack: ItemStack?,
    ) {
        stacks[slot] =
            stack
                ?.takeIf { it.stackSize > 0 }
                ?.apply {
                    stackSize = minOf(stackSize, maxStackSize, inventoryStackLimit)
                }
        markDirty()
    }

    override fun decrStackSize(
        slot: Int,
        count: Int,
    ): ItemStack? {
        val stack = getStackInSlot(slot) ?: return null
        if (count <= 0) return null
        if (count >= stack.stackSize) {
            setInventorySlotContents(slot, null)
            return stack
        }
        return stack.splitStack(count).also { markDirty() }
    }

    override fun getStackInSlotOnClosing(slot: Int): ItemStack? =
        decrStackSize(slot, inventoryStackLimit)

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        for (slot in stacks.indices) {
            stacks[slot]?.let { tag.setTag("Stack$slot", it.writeToNBT(NBTTagCompound())) }
                ?: tag.removeTag("Stack$slot")
        }
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        for (slot in stacks.indices) {
            stacks[slot] = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Stack$slot"))
        }
    }
}
