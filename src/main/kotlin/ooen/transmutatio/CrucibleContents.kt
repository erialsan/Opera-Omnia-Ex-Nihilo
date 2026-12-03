package ooen.transmutatio

import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.network.NetworkManager
import net.minecraft.network.play.server.S35PacketUpdateTileEntity
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.FluidTankInfo
import net.minecraftforge.fluids.IFluidHandler
import ooen.ProcessingInventory
import ooen.collectRainWater

internal const val CRUCIBLE_CAPACITY = 4 * BUCKET_VOLUME

internal const val CRUCIBLE_INPUT = 0

internal class CrucibleContents :
    ProcessingInventory("tile.ooen.fired_crucible.name", 1), IFluidHandler {
    private val crucible: Crucible?
        get() = if (worldObj == null) null else getBlockType() as? Crucible

    private var moltenFluid: Fluid? = null
    val fluid: Fluid?
        get() =
            moltenFluid
                ?: crucible?.let {
                    if (it.isWooden) FluidRegistry.WATER else FluidRegistry.LAVA
                }

    var pending = 0
        private set

    var fluidAmount = 0
        private set

    val total: Int
        get() = pending + fluidAmount

    fun addInput(stack: ItemStack): Boolean {
        val output = crucible?.inputOutput(stack) ?: return false
        if (
            total + output.amount > CRUCIBLE_CAPACITY || (total > 0 && fluid != output.getFluid())
        ) {
            return false
        }
        moltenFluid = output.getFluid()
        pending += output.amount
        changes(sync = true)
        return true
    }

    override fun getAccessibleSlotsFromSide(side: Int): IntArray =
        if (side == ForgeDirection.DOWN.ordinal) intArrayOf() else intArrayOf(CRUCIBLE_INPUT)

    override fun isItemValidForSlot(
        slot: Int,
        stack: ItemStack,
    ): Boolean = slot == CRUCIBLE_INPUT && stack.stackSize > 0 && crucible?.accepts(stack) == true

    override fun canInsertItem(
        slot: Int,
        stack: ItemStack,
        side: Int,
    ): Boolean = side != ForgeDirection.DOWN.ordinal && isItemValidForSlot(slot, stack)

    override fun canExtractItem(
        slot: Int,
        stack: ItemStack,
        side: Int,
    ): Boolean = false

    override fun canFill(
        from: ForgeDirection?,
        fluid: Fluid?,
    ): Boolean {
        val crucible = crucible ?: return false
        return when {
            fluid == null || total >= CRUCIBLE_CAPACITY -> false
            total > 0 && fluid != this.fluid -> false
            crucible.isWooden -> fluid === FluidRegistry.WATER
            else -> CrucibleInputs.produces(fluid)
        }
    }

    override fun fill(
        from: ForgeDirection?,
        resource: FluidStack?,
        doFill: Boolean,
    ): Int {
        if (resource == null || resource.amount <= 0 || resource.tag != null) return 0
        val fluid = resource.getFluid()
        if (!canFill(from, fluid)) return 0
        val amount = minOf(CRUCIBLE_CAPACITY - total, resource.amount)
        if (doFill && !worldObj.isRemote) {
            moltenFluid = fluid
            fluidAmount += amount
            changes(sync = true)
        }
        return amount
    }

    override fun canDrain(
        from: ForgeDirection?,
        fluid: Fluid?,
    ): Boolean = fluidAmount > 0 && (fluid == null || fluid == this.fluid)

    override fun drain(
        from: ForgeDirection?,
        resource: FluidStack?,
        doDrain: Boolean,
    ): FluidStack? {
        if (resource == null || resource.tag != null || resource.getFluid() != fluid) return null
        return drain(from, resource.amount, doDrain)
    }

    override fun drain(
        from: ForgeDirection?,
        maxDrain: Int,
        doDrain: Boolean,
    ): FluidStack? {
        val liquid = fluid ?: return null
        if (maxDrain <= 0 || fluidAmount == 0) return null
        val amount = minOf(maxDrain, fluidAmount)
        if (doDrain && !worldObj.isRemote) {
            fluidAmount -= amount
            if (total == 0) moltenFluid = null
            changes(sync = true)
        }
        return FluidStack(liquid, amount)
    }

    override fun getTankInfo(from: ForgeDirection?): Array<FluidTankInfo> =
        arrayOf(FluidTankInfo(drain(from, fluidAmount, false), CRUCIBLE_CAPACITY))

    override fun updateEntity() {
        if (worldObj.isRemote) return
        val crucible = crucible ?: return
        val stack = getStackInSlot(CRUCIBLE_INPUT)
        if (stack != null && addInput(stack)) decrStackSize(CRUCIBLE_INPUT, 1)
        if (crucible.isWooden) collectRainWater(this, worldObj, xCoord, yCoord, zCoord)
        if (pending == 0) return
        val amount = minOf(pending, crucible.rate(worldObj, xCoord, yCoord, zCoord))
        if (amount == 0) return
        val wasEmpty = fluidAmount == 0
        pending -= amount
        fluidAmount += amount
        changes(sync = wasEmpty || pending == 0 || worldObj.totalWorldTime % 5L == 0L)
    }

    private fun changes(sync: Boolean) {
        markDirty()
        if (sync) worldObj.markBlockForUpdate(xCoord, yCoord, zCoord)
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setInteger("Pending", pending)
        tag.setInteger("FluidAmount", fluidAmount)
        val liquid = moltenFluid
        if (liquid != null) tag.setString("FluidName", liquid.name) else tag.removeTag("FluidName")
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        fluidAmount = tag.getInteger("FluidAmount").coerceIn(0, CRUCIBLE_CAPACITY)
        pending = tag.getInteger("Pending").coerceIn(0, CRUCIBLE_CAPACITY - fluidAmount)
        moltenFluid = FluidRegistry.getFluid(tag.getString("FluidName"))
        if (tag.hasKey("FluidName") && moltenFluid == null) {
            fluidAmount = 0
            pending = 0
        }
    }

    override fun getDescriptionPacket(): S35PacketUpdateTileEntity {
        val tag = NBTTagCompound()
        writeToNBT(tag)
        return S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, tag)
    }

    override fun onDataPacket(
        net: NetworkManager,
        packet: S35PacketUpdateTileEntity,
    ) {
        readFromNBT(packet.func_148857_g())
        worldObj.markBlockRangeForRenderUpdate(xCoord, yCoord, zCoord, xCoord, yCoord, zCoord)
    }
}
