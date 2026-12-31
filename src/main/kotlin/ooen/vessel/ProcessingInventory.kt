package ooen.vessel

import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.inventory.ISidedInventory
import net.minecraft.item.ItemBucketMilk
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.network.NetworkManager
import net.minecraft.network.play.server.S35PacketUpdateTileEntity
import net.minecraft.tileentity.TileEntity
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.IFluidHandler
import ooen.core.blockPos
import ooen.core.collectBlockOutput
import ooen.core.getTileEntity

internal abstract class SyncedTileEntity : TileEntity() {
    protected fun sync() {
        markDirty()
        worldObj?.markBlockForUpdate(xCoord, yCoord, zCoord)
    }

    override fun getDescriptionPacket(): S35PacketUpdateTileEntity =
        S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, NBTTagCompound().also(::writeToNBT))

    override fun onDataPacket(
        net: NetworkManager,
        packet: S35PacketUpdateTileEntity,
    ) {
        readFromNBT(packet.func_148857_g())
        worldObj.markBlockRangeForRenderUpdate(xCoord, yCoord, zCoord, xCoord, yCoord, zCoord)
    }
}

internal abstract class ProcessingInventory(
    private val inventoryName: String,
    size: Int,
) : SyncedTileEntity(), ISidedInventory {
    private val stacks = arrayOfNulls<ItemStack>(size)
    private var collecting = false

    override fun getSizeInventory(): Int = stacks.size

    override fun getInventoryName(): String = inventoryName

    override fun getInventoryStackLimit(): Int = 64

    override fun hasCustomInventoryName(): Boolean = false

    override fun openInventory() {}

    override fun closeInventory() {}

    override fun isUseableByPlayer(player: EntityPlayer): Boolean =
        player.worldObj === worldObj &&
            worldObj.getTileEntity(blockPos()) === this &&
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

    protected open fun onSlotCollected(
        slot: Int,
        player: EntityPlayer,
        stack: ItemStack,
    ) {}

    open fun onFluidDrained(
        player: EntityPlayer,
        fluid: Fluid,
    ) {}

    fun collectSlot(
        slot: Int,
        player: EntityPlayer,
    ): Boolean {
        val stack = getStackInSlot(slot) ?: return false
        if (!worldObj.isRemote && !collecting) {
            collecting = true
            try {
                val remaining = player.collectBlockOutput(worldObj, blockPos(), stack)
                if (remaining?.stackSize != stack.stackSize) {
                    onSlotCollected(slot, player, stack)
                    setInventorySlotContents(slot, remaining)
                }
            } finally {
                collecting = false
            }
        }
        return true
    }

    fun collectContents(player: EntityPlayer): Boolean {
        for (slot in stacks.indices) collectSlot(slot, player)
        return stacks.all { it == null }
    }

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

internal fun <Tank> Tank.useProcessingInput(
    player: EntityPlayer,
    held: ItemStack,
    side: Int,
    accepts: (ItemStack) -> Boolean,
    insert: (ItemStack) -> Boolean,
): Boolean where Tank : ProcessingInventory, Tank : IFluidHandler {
    if (held.stackSize <= 0) return false
    val remainder = vesselContainerRemainder(held)
    return when {
        remainder != null && accepts(held) -> {
            if (!worldObj.isRemote && insert(held) && !player.capabilities.isCreativeMode) {
                player.exchangeBucket(held, remainder)
            }
            true
        }

        player.useFluidContainer(held, this, ForgeDirection.getOrientation(side)) -> {
            true
        }

        !accepts(held) -> {
            false
        }

        else -> {
            if (!worldObj.isRemote && insert(held) && !player.capabilities.isCreativeMode) {
                held.stackSize--
            }
            true
        }
    }
}

internal fun vesselContainerRemainder(stack: ItemStack): ItemStack? =
    when {
        stack.item === Items.milk_bucket -> ItemStack(Items.bucket)
        stack.item === Items.mushroom_stew -> ItemStack(Items.bowl)
        stack.item is ItemBucketMilk ->
            stack.item.getContainerItem(stack) ?: ItemStack(Items.bucket)
        stack.item.hasContainerItem(stack) -> stack.item.getContainerItem(stack)
        else -> null
    }

internal fun ItemStack.isVesselRemainder(): Boolean =
    isEmptyBucket() || item === Items.bowl || item === Items.glass_bottle
