package ooen.transmutatio

import net.minecraft.enchantment.Enchantment
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.FluidTankInfo
import net.minecraftforge.fluids.IFluidHandler
import ooen.vessel.ProcessingVessel
import ooen.vessel.VesselAlchemy
import ooen.vessel.VesselKind
import ooen.vessel.WITCH_WATER_NAME
import ooen.vessel.WITCH_WATER_TICKS
import ooen.vessel.collectRainWater
import ooen.vessel.countNearbyMycelium
import ooen.vessel.isVesselRemainder
import ooen.vessel.maybeGrowMushroom
import ooen.vessel.mixFluidAbove
import ooen.vessel.spawnReactionMobs
import ooen.vessel.vesselContainerRemainder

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
        get() = VesselAlchemy.witchWaterProgress(brewTicks)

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

    private fun hasFullWater(crucible: Crucible): Boolean =
        crucible.isWooden && pending == 0 && fluidAmount == BUCKET_VOLUME

    private fun waterReaction(
        crucible: Crucible,
        stack: ItemStack,
    ): VesselAlchemy.Reaction? {
        if (!hasFullWater(crucible) || fluid !== FluidRegistry.WATER) return null
        return VesselAlchemy.find(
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
        val reaction = waterReaction(crucible, stack)
        return if (reaction != null) craft(reaction, stack.itemDamage) else melt(crucible, stack)
    }

    private fun melt(
        crucible: Crucible,
        stack: ItemStack,
    ): Boolean {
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

    private fun craft(
        reaction: VesselAlchemy.Reaction,
        metadata: Int,
    ): Boolean {
        val liquid = reaction.liquid
        if (liquid != null) {
            moltenFluid = liquid
            changes(sync = true)
        } else {
            val output = reaction.output(metadata) ?: return false
            finishReaction(output)
            reaction.mob?.let { worldObj.spawnReactionMobs(xCoord, yCoord, zCoord, it) }
        }
        return true
    }

    private fun finishReaction(output: ItemStack) {
        moltenFluid = null
        fluidAmount = 0
        setInventorySlotContents(CRUCIBLE_OUTPUT, output)
    }

    override fun setInventorySlotContents(
        slot: Int,
        stack: ItemStack?,
    ) {
        super.setInventorySlotContents(slot, stack)
        if (slot == CRUCIBLE_OUTPUT) changes(sync = true)
    }

    override fun getAccessibleSlotsFromSide(side: Int): IntArray =
        if (side != ForgeDirection.DOWN.ordinal) {
            intArrayOf(CRUCIBLE_INPUT)
        } else if (crucible?.isWooden == true) {
            if (getStackInSlot(CRUCIBLE_INPUT)?.isVesselRemainder() == true) {
                intArrayOf(CRUCIBLE_OUTPUT, CRUCIBLE_INPUT)
            } else {
                intArrayOf(CRUCIBLE_OUTPUT)
            }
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
    ): Boolean =
        side == ForgeDirection.DOWN.ordinal &&
            (slot == CRUCIBLE_OUTPUT || (slot == CRUCIBLE_INPUT && stack.isVesselRemainder()))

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
        processBufferedInput()
        if (crucible.isWooden) {
            collectRainWater(this, worldObj, xCoord, yCoord, zCoord)
            if (hasFullWater(crucible) && fluid === FluidRegistry.WATER) tickWaterRecipes()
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

    private fun processBufferedInput() {
        val stack = getStackInSlot(CRUCIBLE_INPUT) ?: return
        if (!addInput(stack)) return
        val remainder = vesselContainerRemainder(stack)
        if (remainder != null) {
            setInventorySlotContents(CRUCIBLE_INPUT, remainder)
        } else {
            decrStackSize(CRUCIBLE_INPUT, 1)
        }
    }

    private fun tickWaterRecipes() {
        if (brewTicks == 0) {
            val output =
                worldObj.mixFluidAbove(
                    xCoord,
                    yCoord + 1,
                    zCoord,
                    VesselKind.WOODEN_CRUCIBLE,
                    FluidRegistry.WATER,
                )
            if (output != null) {
                finishReaction(ItemStack(output))
                return
            }
        }
        val witchWater = FluidRegistry.getFluid(WITCH_WATER_NAME) ?: return
        val rate = worldObj.countNearbyMycelium(xCoord, yCoord, zCoord)
        if (rate > 0) worldObj.maybeGrowMushroom(xCoord, yCoord, zCoord)
        if (rate > 0 || brewTicks > 0) {
            val step = VesselAlchemy.stepWitchWaterBrew(brewTicks, rate, efficiencyMultiplier)
            brewTicks = step.ticks
            if (step.completed) moltenFluid = witchWater
            changes(sync = step.completed || step.progressChanged)
        }
    }

    private fun changes(sync: Boolean) {
        if (sync) sync() else markDirty()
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
        val capacity = crucible?.capacity ?: PORCELAIN_CRUCIBLE_CAPACITY
        fluidAmount = tag.getInteger("FluidAmount").coerceIn(0, capacity)
        pending = tag.getInteger("Pending").coerceIn(0, capacity - fluidAmount)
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
}
