package ooen.transmutatio

import com.gtnewhorizon.gtnhlib.blockpos.IBlockPos
import com.gtnewhorizon.gtnhlib.util.data.BlockMeta
import com.gtnewhorizon.gtnhlib.util.data.ImmutableBlockMeta
import net.minecraft.enchantment.Enchantment
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.*
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.getBlock
import ooen.core.getBlockMetadata
import ooen.vessel.*

internal val PORCELAIN_CRUCIBLE_CAPACITY: Int
    get() = TransmutatioConfig.crucible.porcelainCapacity

internal const val CRUCIBLE_INPUT = VESSEL_INPUT
internal const val CRUCIBLE_OUTPUT = VESSEL_OUTPUT

internal class CrucibleContents : ProcessingVessel("tile.ooen.fired_crucible.name") {
    private val crucible: Crucible?
        get() = tileBlock as? Crucible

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

    override val canExtractOutputFromBottom: Boolean
        get() = crucible?.isWooden == true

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

    override fun accepts(stack: ItemStack): Boolean {
        val crucible = crucible ?: return false
        if (stack.stackSize <= 0 || product != null || brewTicks > 0) return false
        return crucible.inputOutput(stack) != null || waterReaction(crucible, stack) != null
    }

    override fun processInput(stack: ItemStack): Boolean = addInput(stack)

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
            reaction.mob?.let { vesselWorld?.spawnReactionMobs(it) }
        }
        return true
    }

    private fun finishReaction(output: ItemStack) {
        moltenFluid = null
        fluidAmount = 0
        setInventorySlotContents(CRUCIBLE_OUTPUT, output)
    }

    override fun onFluidDrained(
        player: EntityPlayer,
        fluid: Fluid,
    ) {
        when {
            fluid.name == WITCH_WATER_NAME -> {
                OoenAchievements.grant(player, OoenAchievement.WITCH_WATER)
            }

            crucible?.isWooden == true && fluid === FluidRegistry.WATER -> {
                OoenAchievements.grant(player, OoenAchievement.WOODEN_CRUCIBLE)
            }

            crucible?.isWooden == false && fluid === FluidRegistry.LAVA -> {
                OoenAchievements.grant(player, OoenAchievement.CRUCIBLE_LAVA)
            }
        }
    }

    override fun canFill(
        from: ForgeDirection?,
        fluid: Fluid?,
    ): Boolean {
        val crucible = crucible ?: return false
        return when {
            fluid == null || total >= crucible.capacity || product != null || brewTicks > 0 -> false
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
        if (doFill && vesselWorld?.isRemote != true) {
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
        if (doDrain && vesselWorld?.isRemote != true) {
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
        val world = vesselWorld ?: return
        if (world.isRemote) return
        val crucible = crucible ?: return
        processBufferedInput()
        if (crucible.isWooden) {
            world.collectRain(this)
            if (hasFullWater(crucible) && fluid === FluidRegistry.WATER) {
                tickWaterRecipes(world)
            } else if (brewTicks > 0) {
                brewTicks = 0
                changes(sync = true)
            }
        }
        if (pending == 0) return
        val amount = minOf(pending, effectiveMeltRate(world.blockBelow, crucible))
        if (amount == 0) return
        val wasEmpty = fluidAmount == 0
        pending -= amount
        fluidAmount += amount
        changes(sync = wasEmpty || pending == 0 || world.totalWorldTime % 5L == 0L)
    }

    private fun tickWaterRecipes(world: VesselWorld) {
        if (brewTicks == 0) {
            val output = world.mixFluidAbove(VesselKind.WOODEN_CRUCIBLE, FluidRegistry.WATER)
            if (output != null) {
                finishReaction(ItemStack(output))
                return
            }
        }
        when (val outcome = advanceWitchWaterBrewing(world, brewTicks)) {
            WitchWaterBrewOutcome.Idle -> {
                if (brewTicks > 0) {
                    brewTicks = 0
                    changes(sync = true)
                }
            }

            is WitchWaterBrewOutcome.Advanced -> {
                brewTicks = outcome.ticks
                changes(sync = outcome.progressChanged)
            }

            is WitchWaterBrewOutcome.Completed -> {
                brewTicks = 0
                moltenFluid = outcome.witchWater
                changes(sync = true)
            }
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
        val capacity =
            crucible?.capacity
                ?: maxOf(PORCELAIN_CRUCIBLE_CAPACITY, TransmutatioConfig.crucible.woodenCapacity)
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

internal fun CrucibleContents.effectiveMeltRate(
    below: ImmutableBlockMeta,
    crucible: Crucible,
): Int {
    val fireAspect = if (crucible.isWooden) 0 else level(Enchantment.fireAspect)
    return (crucible.rate(below) + fireAspect) * efficiencyMultiplier
}

internal fun CrucibleContents.effectiveMeltRate(
    world: World,
    pos: IBlockPos,
    crucible: Crucible,
): Int {
    val below = pos.down()
    return effectiveMeltRate(
        BlockMeta(world.getBlock(below), world.getBlockMetadata(below)),
        crucible,
    )
}
