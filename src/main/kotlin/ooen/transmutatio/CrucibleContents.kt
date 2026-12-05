package ooen.transmutatio

import net.minecraft.enchantment.Enchantment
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
import ooen.ProcessingVessel
import ooen.collectRainWater
import ooen.fundamentum.BarrelReactions
import ooen.fundamentum.WITCH_WATER_NAME
import ooen.fundamentum.WITCH_WATER_TICKS
import ooen.fundamentum.mixWithFluidAbove
import ooen.fundamentum.spawnBarrelReactionMobs
import ooen.fundamentum.witchWaterBrewRate

internal const val PORCELAIN_CRUCIBLE_CAPACITY = 4 * BUCKET_VOLUME

internal const val CRUCIBLE_INPUT = 0
internal const val CRUCIBLE_OUTPUT = 1

internal class CrucibleContents :
    ProcessingVessel("tile.ooen.fired_crucible.name", 2), IFluidHandler {
    private val crucible: Crucible?
        get() = if (worldObj == null) null else getBlockType() as? Crucible

    private var moltenFluid: Fluid? = null
    private var brewTicks = 0
    val witchWaterProgress: Int?
        get() = if (brewTicks > 0) brewTicks * 100 / WITCH_WATER_TICKS else null

    val product: ItemStack?
        get() = getStackInSlot(CRUCIBLE_OUTPUT)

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

    private fun waterReaction(crucible: Crucible, stack: ItemStack): BarrelReactions.Reaction? {
        if (!crucible.isWooden || fluidAmount == 0 || fluid !== FluidRegistry.WATER) return null
        return BarrelReactions.find(
            FluidStack(FluidRegistry.WATER, fluidAmount),
            stack,
            inCrucible = true,
        )
    }

    fun accepts(stack: ItemStack): Boolean {
        val crucible = crucible ?: return false
        if (stack.stackSize <= 0 || product != null || brewTicks > 0) return false
        return crucible.inputOutput(stack) != null || waterReaction(crucible, stack) != null
    }

    fun addInput(stack: ItemStack): Boolean {
        val crucible = crucible ?: return false
        if (stack.stackSize <= 0 || product != null || brewTicks > 0) return false
        val reaction =
            if (fluidAmount == BUCKET_VOLUME && pending == 0) waterReaction(crucible, stack)
            else null
        return if (reaction != null) craft(reaction, stack.itemDamage) else melt(crucible, stack)
    }

    private fun melt(crucible: Crucible, stack: ItemStack): Boolean {
        val output = crucible.inputOutput(stack) ?: return false
        if (
            total + output.amount > crucible.capacity || (total > 0 && fluid != output.getFluid())
        ) {
            return false
        }
        moltenFluid = output.getFluid()
        pending += output.amount
        changes(sync = true)
        return true
    }

    private fun craft(reaction: BarrelReactions.Reaction, metadata: Int): Boolean {
        val liquid = reaction.liquid
        if (liquid != null) {
            moltenFluid = liquid
            changes(sync = true)
        } else {
            val output = reaction.output(metadata) ?: return false
            finishReaction(output)
            reaction.mob?.let { worldObj.spawnBarrelReactionMobs(xCoord, yCoord, zCoord, it) }
        }
        return true
    }

    private fun finishReaction(output: ItemStack) {
        moltenFluid = null
        fluidAmount = 0
        setInventorySlotContents(CRUCIBLE_OUTPUT, output)
    }

    override fun setInventorySlotContents(slot: Int, stack: ItemStack?) {
        super.setInventorySlotContents(slot, stack)
        if (slot == CRUCIBLE_OUTPUT) changes(sync = true)
    }

    override fun getAccessibleSlotsFromSide(side: Int): IntArray =
        if (side != ForgeDirection.DOWN.ordinal) {
            intArrayOf(CRUCIBLE_INPUT)
        } else if (crucible?.isWooden == true) {
            intArrayOf(CRUCIBLE_OUTPUT)
        } else {
            intArrayOf()
        }

    override fun isItemValidForSlot(
        slot: Int,
        stack: ItemStack,
    ): Boolean = slot == CRUCIBLE_INPUT && accepts(stack)

    override fun canInsertItem(
        slot: Int,
        stack: ItemStack,
        side: Int,
    ): Boolean = side != ForgeDirection.DOWN.ordinal && isItemValidForSlot(slot, stack)

    override fun canExtractItem(
        slot: Int,
        stack: ItemStack,
        side: Int,
    ): Boolean = slot == CRUCIBLE_OUTPUT && side == ForgeDirection.DOWN.ordinal

    override fun canFill(
        from: ForgeDirection?,
        fluid: Fluid?,
    ): Boolean {
        val crucible = crucible ?: return false
        return when {
            fluid == null || total >= crucible.capacity || product != null -> false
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
        val capacity = crucible?.capacity ?: return 0
        val fluid = resource.getFluid()
        if (!canFill(from, fluid)) return 0
        val amount = minOf(capacity - total, resource.amount)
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
    ): Boolean = brewTicks == 0 && fluidAmount > 0 && (fluid == null || fluid == this.fluid)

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
        if (maxDrain <= 0 || !canDrain(from, liquid)) return null
        val amount = minOf(maxDrain, fluidAmount)
        if (doDrain && !worldObj.isRemote) {
            fluidAmount -= amount
            if (total == 0) moltenFluid = null
            changes(sync = true)
        }
        return FluidStack(liquid, amount)
    }

    override fun getTankInfo(from: ForgeDirection?): Array<FluidTankInfo> =
        arrayOf(
            FluidTankInfo(
                fluid?.takeIf { fluidAmount > 0 }?.let { FluidStack(it, fluidAmount) },
                crucible?.capacity ?: PORCELAIN_CRUCIBLE_CAPACITY,
            )
        )

    override fun updateEntity() {
        if (worldObj.isRemote) return
        val crucible = crucible ?: return
        val stack = getStackInSlot(CRUCIBLE_INPUT)
        if (stack != null && addInput(stack)) decrStackSize(CRUCIBLE_INPUT, 1)
        if (crucible.isWooden) {
            collectRainWater(this, worldObj, xCoord, yCoord, zCoord)
            if (pending == 0 && fluidAmount == BUCKET_VOLUME && fluid === FluidRegistry.WATER) {
                tickWaterRecipes()
            }
        }
        if (pending == 0) return
        val fireAspect = if (crucible.isWooden) 0 else level(Enchantment.fireAspect)
        val rate = crucible.rate(worldObj, xCoord, yCoord, zCoord) + fireAspect
        val amount = minOf(pending, rate * efficiencyMultiplier)
        if (amount == 0) return
        val wasEmpty = fluidAmount == 0
        pending -= amount
        fluidAmount += amount
        changes(sync = wasEmpty || pending == 0 || worldObj.totalWorldTime % 5L == 0L)
    }

    private fun tickWaterRecipes() {
        if (brewTicks == 0) {
            val output =
                mixWithFluidAbove(
                    FluidRegistry.WATER,
                    worldObj.getBlock(xCoord, yCoord + 1, zCoord),
                )
            if (output != null) {
                finishReaction(ItemStack(output))
                return
            }
        }
        val witchWater = FluidRegistry.getFluid(WITCH_WATER_NAME) ?: return
        val previous = witchWaterProgress
        val rate = worldObj.witchWaterBrewRate(xCoord, yCoord, zCoord)
        if (rate > 0 || brewTicks > 0) {
            brewTicks = if (rate == 0) 0 else brewTicks + rate * efficiencyMultiplier
            val complete = brewTicks >= WITCH_WATER_TICKS
            if (complete) {
                moltenFluid = witchWater
                brewTicks = 0
            }
            changes(sync = complete || previous != witchWaterProgress)
        }
    }

    private fun changes(sync: Boolean) {
        markDirty()
        if (sync) worldObj.markBlockForUpdate(xCoord, yCoord, zCoord)
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setInteger("Pending", pending)
        tag.setInteger("FluidAmount", fluidAmount)
        tag.setInteger("WitchWaterTicks", brewTicks)
        val liquid = moltenFluid
        if (liquid != null) tag.setString("FluidName", liquid.name) else tag.removeTag("FluidName")
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        // Preserve water above the new wooden capacity in older saves until it is drained.
        fluidAmount = tag.getInteger("FluidAmount").coerceIn(0, PORCELAIN_CRUCIBLE_CAPACITY)
        pending = tag.getInteger("Pending").coerceIn(0, PORCELAIN_CRUCIBLE_CAPACITY - fluidAmount)
        moltenFluid = FluidRegistry.getFluid(tag.getString("FluidName"))
        if (tag.hasKey("FluidName") && moltenFluid == null) {
            fluidAmount = 0
            pending = 0
        }
        brewTicks =
            if (
                fluidAmount == BUCKET_VOLUME && pending == 0 && moltenFluid === FluidRegistry.WATER
            ) {
                tag.getInteger("WitchWaterTicks").coerceIn(0, WITCH_WATER_TICKS - 1)
            } else {
                0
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
