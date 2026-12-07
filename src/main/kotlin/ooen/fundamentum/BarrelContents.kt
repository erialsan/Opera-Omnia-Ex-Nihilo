package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.FluidTankInfo
import net.minecraftforge.fluids.IFluidHandler
import ooen.ProcessingVessel
import ooen.VesselAlchemy
import ooen.WITCH_WATER_NAME
import ooen.WITCH_WATER_TICKS
import ooen.isVesselRemainder
import ooen.vesselContainerRemainder

internal const val HOT_FLUID_TEMPERATURE = 301
private const val SUMMON_SECONDS = 30
private const val COMPOST_SYNC_TICKS = 10
private const val MILK_CURDLE_TICKS = 600
private const val SLIME_BLOCK_BALLS = 9
private const val STATE_TAG = "BarrelState"

internal const val BARREL_INPUT = 0
internal const val BARREL_OUTPUT = 1

internal sealed interface BarrelState {
    data object Empty : BarrelState

    data class Composting(
        val fill: Int,
        val ticksRemaining: Int,
        val product: ItemStack,
    ) : BarrelState {
        val progress: Int
            get() =
                if (fill == COMPOST_CAPACITY) {
                    (COMPOST_TICKS - ticksRemaining) * 100 / COMPOST_TICKS
                } else {
                    0
                }
    }

    data class Liquid(val fluid: FluidStack) : BarrelState

    data class Brewing(val fluid: FluidStack, val ticks: Int) : BarrelState {
        val progress: Int
            get() = VesselAlchemy.witchWaterProgress(ticks) ?: 0
    }

    data class Curdling(val fluid: FluidStack, val ticks: Int) : BarrelState

    data class Summoning(
        val fluid: FluidStack,
        val doll: ItemStack,
        val remainingSeconds: Int,
    ) : BarrelState

    data class Solid(val product: ItemStack) : BarrelState
}

internal class BarrelContents : ProcessingVessel("tile.ooen.barrel.name", 2), IFluidHandler {
    private sealed interface Mode {
        data object Empty : Mode

        class Composting(
            var fill: Int,
            var ticksRemaining: Int,
            var product: ItemStack,
        ) : Mode

        class Liquid(var fluid: FluidStack) : Mode

        class Brewing(val fluid: FluidStack, var ticks: Int) : Mode

        class Curdling(val fluid: FluidStack, var ticks: Int) : Mode

        class Summoning(
            val fluid: FluidStack,
            val doll: ItemStack,
            var remainingSeconds: Int,
            var ticksUntilCheck: Int = 20,
        ) : Mode
    }

    private var mode: Mode = Mode.Empty
    internal var worldAdapter: BarrelWorld? = null

    private fun barrelWorld(): BarrelWorld? =
        worldAdapter ?: worldObj?.let { ForgeBarrelWorld(it, xCoord, yCoord, zCoord) }

    val state: BarrelState
        get() {
            product?.let {
                return BarrelState.Solid(it)
            }
            return when (val current = mode) {
                Mode.Empty -> BarrelState.Empty
                is Mode.Composting ->
                    BarrelState.Composting(current.fill, current.ticksRemaining, current.product)
                is Mode.Liquid -> BarrelState.Liquid(current.fluid.copy())
                is Mode.Brewing -> BarrelState.Brewing(current.fluid.copy(), current.ticks)
                is Mode.Curdling -> BarrelState.Curdling(current.fluid.copy(), current.ticks)
                is Mode.Summoning ->
                    BarrelState.Summoning(
                        current.fluid.copy(),
                        current.doll.copy(),
                        current.remainingSeconds,
                    )
            }
        }

    val product: ItemStack?
        get() = getStackInSlot(BARREL_OUTPUT)

    val compostFill: Int
        get() = (mode as? Mode.Composting)?.fill ?: 0

    val compostProgress: Int
        get() = (state as? BarrelState.Composting)?.progress ?: 0

    val liquid: FluidStack?
        get() =
            when (val current = mode) {
                is Mode.Liquid -> current.fluid.copy()
                is Mode.Brewing -> current.fluid.copy()
                is Mode.Curdling -> current.fluid.copy()
                is Mode.Summoning -> current.fluid.copy()
                Mode.Empty,
                is Mode.Composting -> null
            }

    val witchWaterProgress: Int?
        get() = (mode as? Mode.Brewing)?.let { VesselAlchemy.witchWaterProgress(it.ticks) }

    val summonSeconds: Int?
        get() = (mode as? Mode.Summoning)?.remainingSeconds

    override fun setInventorySlotContents(
        slot: Int,
        stack: ItemStack?,
    ) {
        super.setInventorySlotContents(slot, stack)
        if (slot == BARREL_OUTPUT) sync()
    }

    override fun getAccessibleSlotsFromSide(side: Int): IntArray =
        if (side == ForgeDirection.DOWN.ordinal) {
            if (getStackInSlot(BARREL_INPUT)?.isVesselRemainder() == true) {
                intArrayOf(BARREL_OUTPUT, BARREL_INPUT)
            } else {
                intArrayOf(BARREL_OUTPUT)
            }
        } else {
            intArrayOf(BARREL_INPUT)
        }

    override fun isItemValidForSlot(
        slot: Int,
        stack: ItemStack,
    ): Boolean = slot == BARREL_INPUT && accepts(stack)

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
            (slot == BARREL_OUTPUT || (slot == BARREL_INPUT && stack.isVesselRemainder()))

    fun accepts(stack: ItemStack): Boolean {
        if (product != null || stack.stackSize <= 0) return false
        return when (val current = mode) {
            Mode.Empty -> PlantInputs.acceptsCompost(stack)
            is Mode.Composting ->
                current.fill < COMPOST_CAPACITY &&
                    PlantInputs.acceptsCompost(stack) &&
                    current.product.isItemEqual(PlantInputs.compostProduct(stack))
            is Mode.Liquid -> acceptsLiquidInput(current.fluid, stack)
            is Mode.Curdling -> acceptsLiquidInput(current.fluid, stack)
            is Mode.Brewing,
            is Mode.Summoning -> false
        }
    }

    private fun acceptsLiquidInput(fluid: FluidStack, stack: ItemStack): Boolean {
        if (fluid.amount < BUCKET_VOLUME) return false
        val summoningDoll = stack.item as? SummoningDoll
        return if (summoningDoll != null) {
            summoningDoll.acceptsFluid(fluid.getFluid().name)
        } else {
            VesselAlchemy.find(fluid, stack) != null
        }
    }

    fun process(stack: ItemStack): Boolean {
        if (!accepts(stack)) return false
        return when (val current = mode) {
            Mode.Empty -> {
                val fill = PlantInputs.compostUnits(stack).coerceAtMost(COMPOST_CAPACITY)
                mode = Mode.Composting(fill, COMPOST_TICKS, PlantInputs.compostProduct(stack))
                sync()
                true
            }

            is Mode.Composting -> {
                current.fill =
                    (current.fill + PlantInputs.compostUnits(stack)).coerceAtMost(COMPOST_CAPACITY)
                if (current.fill == COMPOST_CAPACITY) current.ticksRemaining = COMPOST_TICKS
                sync()
                true
            }

            is Mode.Liquid -> processLiquidInput(current.fluid, stack)
            is Mode.Curdling -> processLiquidInput(current.fluid, stack)
            is Mode.Brewing,
            is Mode.Summoning -> false
        }
    }

    private fun processLiquidInput(fluid: FluidStack, stack: ItemStack): Boolean {
        if (fluid.amount < BUCKET_VOLUME) return false
        return if (stack.item is SummoningDoll) {
            startSummoning(fluid, stack)
        } else {
            processReaction(fluid, stack)
        }
    }

    private fun startSummoning(fluid: FluidStack, stack: ItemStack): Boolean {
        val world = barrelWorld() ?: return false
        if (world.isPeaceful) return false
        mode = Mode.Summoning(fluid.copy(), stack.copy().apply { stackSize = 1 }, SUMMON_SECONDS)
        sync()
        return true
    }

    private fun processReaction(
        fluid: FluidStack,
        stack: ItemStack,
    ): Boolean {
        val reaction = VesselAlchemy.find(fluid, stack) ?: return false
        val outputFluid = reaction.liquid
        if (outputFluid != null) {
            setLiquid(FluidStack(outputFluid, BUCKET_VOLUME))
        } else {
            val output = reaction.output(stack.itemDamage) ?: return false
            finishReaction(output)
            reaction.mob?.let { barrelWorld()?.spawnReactionMobs(it) }
        }
        return true
    }

    private fun finishReaction(output: ItemStack) {
        mode = Mode.Empty
        setInventorySlotContents(BARREL_OUTPUT, output.copy())
    }

    override fun updateEntity() {
        val world = barrelWorld() ?: return
        if (world.isRemote) return
        tickCompost()
        processBufferedInput()
        val current = mode
        if (current is Mode.Summoning) {
            tickSummon(world, current)
            return
        }
        if (getStackInSlot(BARREL_INPUT) == null) {
            world.collectRain(this)
        }
        tickLiquid(world)
    }

    private fun tickCompost() {
        val compost = mode as? Mode.Composting ?: return
        if (compost.fill != COMPOST_CAPACITY) return
        compost.ticksRemaining -= efficiencyMultiplier
        if (compost.ticksRemaining <= 0) {
            val result = compost.product
            mode = Mode.Empty
            setInventorySlotContents(BARREL_OUTPUT, result)
        } else if (compost.ticksRemaining % COMPOST_SYNC_TICKS == 0) {
            sync()
        } else {
            markDirty()
        }
    }

    private fun processBufferedInput() {
        val input = getStackInSlot(BARREL_INPUT) ?: return
        if (!process(input)) return
        val remainder = vesselContainerRemainder(input)
        if (remainder != null) {
            setInventorySlotContents(BARREL_INPUT, remainder)
        } else {
            decrStackSize(BARREL_INPUT, 1)
        }
    }

    private fun tickLiquid(world: BarrelWorld) {
        when (val current = mode) {
            is Mode.Brewing -> tickBrewing(world, current)
            is Mode.Curdling -> tickLiquidActive(world, current.fluid, current.ticks)
            is Mode.Liquid -> tickLiquidActive(world, current.fluid, curdleTicks = 0)
            Mode.Empty,
            is Mode.Composting,
            is Mode.Summoning -> Unit
        }
    }

    private fun tickLiquidActive(world: BarrelWorld, current: FluidStack, curdleTicks: Int) {
        if (current.amount >= BUCKET_VOLUME) {
            val fluid = current.getFluid()
            val mixed = world.mixFluidAbove(fluid)
            if (mixed != null) {
                finishReaction(ItemStack(mixed))
                return
            }
            if (fluid === FluidRegistry.WATER && startOrAdvanceBrewing(world, current, 0)) {
                return
            }
            if (fluid.name == MILK_FLUID_NAME) {
                if (tickCurdling(world, current, curdleTicks)) return
            }
        }
        if ((getBlockType() as? CompostBarrel)?.canSeep == true) {
            val drained = world.applySeepage(current.copy())
            if (drained > 0) {
                val remaining = current.amount - drained
                setLiquid(current.copy().apply { amount = remaining }.takeIf { remaining > 0 })
            }
        }
    }

    private fun tickBrewing(world: BarrelWorld, brewing: Mode.Brewing) {
        startOrAdvanceBrewing(world, brewing.fluid, brewing.ticks)
    }

    private fun startOrAdvanceBrewing(
        world: BarrelWorld,
        fluid: FluidStack,
        currentTicks: Int,
    ): Boolean {
        val witchWater = FluidRegistry.getFluid(WITCH_WATER_NAME) ?: return false
        val nearbyMycelium = world.nearbyMycelium()
        if (nearbyMycelium > 0) world.maybeGrowMushroom()
        val step =
            VesselAlchemy.stepWitchWaterBrew(currentTicks, nearbyMycelium, efficiencyMultiplier)
        if (step.completed) {
            setLiquid(FluidStack(witchWater, BUCKET_VOLUME))
            return true
        }
        if (step.ticks == 0) {
            if (mode is Mode.Brewing) {
                mode = Mode.Liquid(fluid)
                sync()
            }
            return false
        }
        val brewing = mode as? Mode.Brewing
        if (brewing != null) {
            brewing.ticks = step.ticks
        } else {
            mode = Mode.Brewing(fluid, step.ticks)
        }
        if (step.progressChanged) sync() else markDirty()
        return true
    }

    private fun tickCurdling(
        world: BarrelWorld,
        fluid: FluidStack,
        previousTicks: Int,
    ): Boolean {
        val nextTicks = if (world.isMyceliumBelow()) previousTicks + efficiencyMultiplier else 0
        if (nextTicks >= MILK_CURDLE_TICKS) {
            val slime = GameRegistry.findBlock("etfuturum", "slime")
            finishReaction(
                slime?.let(::ItemStack) ?: ItemStack(Items.slime_ball, SLIME_BLOCK_BALLS)
            )
            return true
        }
        if (nextTicks > 0) {
            val curdling = mode as? Mode.Curdling
            if (curdling != null) curdling.ticks = nextTicks
            else mode = Mode.Curdling(fluid, nextTicks)
        } else if (mode is Mode.Curdling) {
            mode = Mode.Liquid(fluid)
        }
        if (nextTicks != previousTicks) markDirty()
        return false
    }

    override fun canFill(
        from: ForgeDirection?,
        fluid: Fluid?,
    ): Boolean {
        if (fluid == null || !getBlockType().allowsBarrelFluid(fluid) || product != null) {
            return false
        }
        return when (val current = mode) {
            Mode.Empty -> true
            is Mode.Liquid ->
                current.fluid.getFluid() == fluid && current.fluid.amount < BUCKET_VOLUME
            is Mode.Composting,
            is Mode.Brewing,
            is Mode.Curdling,
            is Mode.Summoning -> false
        }
    }

    override fun fill(
        from: ForgeDirection?,
        resource: FluidStack?,
        doFill: Boolean,
    ): Int {
        if (resource == null || resource.amount <= 0 || !canFill(from, resource.getFluid())) {
            return 0
        }
        val current = (mode as? Mode.Liquid)?.fluid
        if (current != null && !current.isFluidEqual(resource)) return 0
        val present = current?.amount ?: 0
        val accepted = minOf(BUCKET_VOLUME - present, resource.amount)
        if (doFill && barrelWorld()?.isRemote != true) {
            setLiquid(resource.copy().apply { amount = present + accepted })
        }
        return accepted
    }

    override fun canDrain(
        from: ForgeDirection?,
        fluid: Fluid?,
    ): Boolean {
        val current =
            when (val m = mode) {
                is Mode.Liquid -> m.fluid
                is Mode.Curdling -> m.fluid
                else -> return false
            }
        return fluid == null || current.getFluid() == fluid
    }

    override fun drain(
        from: ForgeDirection?,
        resource: FluidStack?,
        doDrain: Boolean,
    ): FluidStack? {
        if (resource == null || liquid?.isFluidEqual(resource) != true) return null
        return drain(from, resource.amount, doDrain)
    }

    override fun drain(
        from: ForgeDirection?,
        maxDrain: Int,
        doDrain: Boolean,
    ): FluidStack? {
        val current =
            when (val m = mode) {
                is Mode.Liquid -> m.fluid
                is Mode.Curdling -> m.fluid
                else -> return null
            }
        if (maxDrain <= 0) return null
        val amount = minOf(current.amount, maxDrain)
        if (doDrain && barrelWorld()?.isRemote != true) {
            val remaining = current.amount - amount
            setLiquid(current.copy().apply { this.amount = remaining }.takeIf { remaining > 0 })
        }
        return current.copy().apply { this.amount = amount }
    }

    override fun getTankInfo(from: ForgeDirection?): Array<FluidTankInfo> =
        arrayOf(FluidTankInfo(liquid, BUCKET_VOLUME))

    private fun setLiquid(fluid: FluidStack?) {
        mode = if (fluid != null && fluid.amount > 0) Mode.Liquid(fluid) else Mode.Empty
        sync()
    }

    private fun tickSummon(world: BarrelWorld, summoning: Mode.Summoning) {
        val doll = summoning.doll.item as? SummoningDoll ?: return
        if (--summoning.ticksUntilCheck > 0) return
        summoning.ticksUntilCheck = 20
        if (world.isPeaceful) return
        if (summoning.remainingSeconds > 0) {
            summoning.remainingSeconds =
                (summoning.remainingSeconds - efficiencyMultiplier).coerceAtLeast(0)
            sync()
        }
        if (summoning.remainingSeconds <= 0 && world.spawnDoll(doll)) {
            if (world.isBarrelPresent(this)) {
                setLiquid(null)
            } else {
                mode = Mode.Empty
            }
        }
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        val stateTag = NBTTagCompound()
        when (val current = mode) {
            Mode.Empty -> stateTag.setString("State", "empty")
            is Mode.Composting -> {
                stateTag.setString("State", "composting")
                stateTag.setInteger("CompostFill", current.fill)
                stateTag.setInteger("CompostTicks", current.ticksRemaining)
                stateTag.setTag("CompostProduct", current.product.writeToNBT(NBTTagCompound()))
            }

            is Mode.Liquid -> {
                stateTag.setString("State", "liquid")
                stateTag.setTag("Liquid", current.fluid.writeToNBT(NBTTagCompound()))
            }

            is Mode.Brewing -> {
                stateTag.setString("State", "brewing")
                stateTag.setTag("Liquid", current.fluid.writeToNBT(NBTTagCompound()))
                stateTag.setInteger("WitchWaterTicks", current.ticks)
            }

            is Mode.Curdling -> {
                stateTag.setString("State", "curdling")
                stateTag.setTag("Liquid", current.fluid.writeToNBT(NBTTagCompound()))
                stateTag.setInteger("MilkTicks", current.ticks)
            }

            is Mode.Summoning -> {
                stateTag.setString("State", "summoning")
                stateTag.setTag("Liquid", current.fluid.writeToNBT(NBTTagCompound()))
                stateTag.setTag("SummoningDoll", current.doll.writeToNBT(NBTTagCompound()))
                stateTag.setInteger("SummonSeconds", current.remainingSeconds)
            }
        }
        tag.setTag(STATE_TAG, stateTag)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        val stateTag = tag.getCompoundTag(STATE_TAG)
        mode =
            when (stateTag.getString("State")) {
                "composting" -> readComposting(stateTag)
                "liquid" -> readLiquid(stateTag)?.let(Mode::Liquid) ?: Mode.Empty
                "brewing" -> readBrewing(stateTag)
                "curdling" -> readCurdling(stateTag)
                "summoning" -> readSummoning(stateTag)
                else -> Mode.Empty
            }
    }

    private fun readComposting(tag: NBTTagCompound): Mode {
        val fill = tag.getInteger("CompostFill").coerceIn(0, COMPOST_CAPACITY)
        if (fill == 0) return Mode.Empty
        val ticks =
            if (tag.hasKey("CompostTicks")) {
                tag.getInteger("CompostTicks").coerceIn(1, COMPOST_TICKS)
            } else {
                COMPOST_TICKS
            }
        val product =
            ItemStack.loadItemStackFromNBT(tag.getCompoundTag("CompostProduct"))
                ?: ItemStack(Blocks.dirt)
        return Mode.Composting(fill, ticks, product)
    }

    private fun readLiquid(tag: NBTTagCompound): FluidStack? =
        FluidStack.loadFluidStackFromNBT(tag.getCompoundTag("Liquid"))
            ?.apply { amount = amount.coerceAtMost(BUCKET_VOLUME) }
            ?.takeIf { it.amount > 0 }

    private fun readBrewing(tag: NBTTagCompound): Mode {
        val fluid = readLiquid(tag) ?: return Mode.Empty
        val ticks = tag.getInteger("WitchWaterTicks").coerceIn(0, WITCH_WATER_TICKS - 1)
        return if (
            fluid.amount == BUCKET_VOLUME && fluid.getFluid() === FluidRegistry.WATER && ticks > 0
        ) {
            Mode.Brewing(fluid, ticks)
        } else {
            Mode.Liquid(fluid)
        }
    }

    private fun readCurdling(tag: NBTTagCompound): Mode {
        val fluid = readLiquid(tag) ?: return Mode.Empty
        val ticks = tag.getInteger("MilkTicks").coerceIn(0, MILK_CURDLE_TICKS - 1)
        return if (fluid.getFluid().name == MILK_FLUID_NAME && ticks > 0) {
            Mode.Curdling(fluid, ticks)
        } else {
            Mode.Liquid(fluid)
        }
    }

    private fun readSummoning(tag: NBTTagCompound): Mode {
        val fluid = readLiquid(tag) ?: return Mode.Empty
        val doll =
            ItemStack.loadItemStackFromNBT(tag.getCompoundTag("SummoningDoll"))?.takeIf {
                it.item is SummoningDoll
            } ?: return Mode.Liquid(fluid)
        val seconds = tag.getInteger("SummonSeconds").coerceIn(0, SUMMON_SECONDS)
        return Mode.Summoning(fluid, doll, seconds)
    }
}

private fun Block?.allowsBarrelFluid(fluid: Fluid): Boolean =
    (this as? CompostBarrel)?.acceptsHotFluids == true || fluid.temperature < HOT_FLUID_TEMPERATURE
