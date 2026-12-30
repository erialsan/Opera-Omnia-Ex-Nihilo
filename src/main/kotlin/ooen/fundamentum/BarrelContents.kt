package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.*
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.blockPos
import ooen.vessel.*

internal const val HOT_FLUID_TEMPERATURE = 301
private val SUMMON_SECONDS: Int
    get() = FundamentumConfig.barrel.summonSeconds
private const val COMPOST_SYNC_TICKS = 10
private val MILK_CURDLE_TICKS: Int
    get() = FundamentumConfig.barrel.milkCurdleTicks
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

    data class Brewing(
        val fluid: FluidStack,
        val ticks: Int,
    ) : BarrelState {
        val progress: Int
            get() = VesselAlchemy.witchWaterProgress(ticks) ?: 0
    }

    data class Curdling(
        val fluid: FluidStack,
        val ticks: Int,
    ) : BarrelState

    data class Summoning(
        val fluid: FluidStack,
        val doll: ItemStack,
        val remainingSeconds: Int,
    ) : BarrelState

    data class Solid(val product: ItemStack) : BarrelState
}

private sealed interface BarrelMode {
    data object Empty : BarrelMode

    class Composting(
        var fill: Int,
        var ticksRemaining: Int,
        var product: ItemStack,
    ) : BarrelMode

    class Liquid(var fluid: FluidStack) : BarrelMode

    class Brewing(
        val fluid: FluidStack,
        var ticks: Int,
    ) : BarrelMode

    class Curdling(
        val fluid: FluidStack,
        var ticks: Int,
    ) : BarrelMode

    class Summoning(
        val fluid: FluidStack,
        val doll: ItemStack,
        var remainingSeconds: Int,
        var ticksUntilCheck: Int = 20,
    ) : BarrelMode
}

internal class BarrelContents : ProcessingVessel("tile.ooen.barrel.name", 2), IFluidHandler {
    private var mode: BarrelMode = BarrelMode.Empty
    internal var worldAdapter: BarrelWorld? = null

    private val barrelWorld: BarrelWorld?
        get() = worldAdapter ?: worldObj?.let { ForgeBarrelWorld(it, blockPos()) }

    val state: BarrelState
        get() {
            product?.let {
                return BarrelState.Solid(it)
            }
            return when (val current = mode) {
                BarrelMode.Empty -> {
                    BarrelState.Empty
                }

                is BarrelMode.Composting -> {
                    BarrelState.Composting(current.fill, current.ticksRemaining, current.product)
                }

                is BarrelMode.Liquid -> {
                    BarrelState.Liquid(current.fluid.copy())
                }

                is BarrelMode.Brewing -> {
                    BarrelState.Brewing(current.fluid.copy(), current.ticks)
                }

                is BarrelMode.Curdling -> {
                    BarrelState.Curdling(current.fluid.copy(), current.ticks)
                }

                is BarrelMode.Summoning -> {
                    BarrelState.Summoning(
                        current.fluid.copy(),
                        current.doll.copy(),
                        current.remainingSeconds,
                    )
                }
            }
        }

    val product: ItemStack?
        get() = getStackInSlot(BARREL_OUTPUT)

    val compostFill: Int
        get() = (mode as? BarrelMode.Composting)?.fill ?: 0

    val compostProgress: Int
        get() = (state as? BarrelState.Composting)?.progress ?: 0

    val liquid: FluidStack?
        get() =
            when (val current = mode) {
                is BarrelMode.Liquid -> current.fluid.copy()

                is BarrelMode.Brewing -> current.fluid.copy()

                is BarrelMode.Curdling -> current.fluid.copy()

                is BarrelMode.Summoning -> current.fluid.copy()

                BarrelMode.Empty,
                is BarrelMode.Composting -> null
            }

    val witchWaterProgress: Int?
        get() = (mode as? BarrelMode.Brewing)?.let { VesselAlchemy.witchWaterProgress(it.ticks) }

    val summonSeconds: Int?
        get() = (mode as? BarrelMode.Summoning)?.remainingSeconds

    private var inputIsRemainder = false
    private var outputFromCompost = false

    internal val isCompostOutput: Boolean
        get() = outputFromCompost && product != null

    override fun setInventorySlotContents(
        slot: Int,
        stack: ItemStack?,
    ) {
        if (slot == BARREL_INPUT) inputIsRemainder = false
        if (slot == BARREL_OUTPUT && (stack == null || stack.stackSize <= 0)) {
            outputFromCompost = false
        }
        super.setInventorySlotContents(slot, stack)
        if (slot == BARREL_OUTPUT) sync()
    }

    override fun onSlotCollected(
        slot: Int,
        player: EntityPlayer,
        stack: ItemStack,
    ) {
        if (slot == BARREL_OUTPUT) {
            if (outputFromCompost) OoenAchievements.grant(player, OoenAchievement.COMPOST_BARREL)
            if (stack.isBarrelSlimeOutput()) {
                OoenAchievements.grant(player, OoenAchievement.SLIME_BARREL)
            }
        }
    }

    override fun onFluidDrained(
        player: EntityPlayer,
        fluid: Fluid,
    ) {
        if (fluid.name == WITCH_WATER_NAME) {
            OoenAchievements.grant(player, OoenAchievement.WITCH_WATER)
        }
    }

    override fun getAccessibleSlotsFromSide(side: Int): IntArray =
        if (side == ForgeDirection.DOWN.ordinal) {
            if (
                getStackInSlot(BARREL_INPUT)?.let { inputIsRemainder || it.isVesselRemainder() } ==
                    true
            ) {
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
            (slot == BARREL_OUTPUT ||
                (slot == BARREL_INPUT && (inputIsRemainder || stack.isVesselRemainder())))

    fun accepts(stack: ItemStack): Boolean {
        if (product != null || stack.stackSize <= 0) return false
        return when (val current = mode) {
            BarrelMode.Empty -> {
                PlantInputs.acceptsCompost(stack)
            }

            is BarrelMode.Composting -> {
                current.fill < COMPOST_CAPACITY &&
                    PlantInputs.acceptsCompost(stack) &&
                    current.product.isItemEqual(PlantInputs.compostProduct(stack))
            }

            is BarrelMode.Liquid -> {
                acceptsLiquidInput(current.fluid, stack)
            }

            is BarrelMode.Curdling -> {
                acceptsLiquidInput(current.fluid, stack)
            }

            is BarrelMode.Brewing,
            is BarrelMode.Summoning -> {
                false
            }
        }
    }

    fun process(stack: ItemStack): Boolean {
        if (!accepts(stack)) return false
        return when (val current = mode) {
            BarrelMode.Empty -> {
                val fill = PlantInputs.compostUnits(stack).coerceAtMost(COMPOST_CAPACITY)
                mode = BarrelMode.Composting(fill, COMPOST_TICKS, PlantInputs.compostProduct(stack))
                sync()
                true
            }

            is BarrelMode.Composting -> {
                current.fill =
                    (current.fill + PlantInputs.compostUnits(stack)).coerceAtMost(COMPOST_CAPACITY)
                if (current.fill == COMPOST_CAPACITY) current.ticksRemaining = COMPOST_TICKS
                sync()
                true
            }

            is BarrelMode.Liquid -> {
                processLiquidInput(current.fluid, stack)
            }

            is BarrelMode.Curdling -> {
                processLiquidInput(current.fluid, stack)
            }

            is BarrelMode.Brewing,
            is BarrelMode.Summoning -> {
                false
            }
        }
    }

    private fun processLiquidInput(
        fluid: FluidStack,
        stack: ItemStack,
    ): Boolean {
        if (fluid.amount < BUCKET_VOLUME) return false
        return if (stack.item is SummoningDoll) {
            val world = barrelWorld
            if (world == null || world.isPeaceful) {
                false
            } else {
                mode =
                    BarrelMode.Summoning(
                        fluid.copy(),
                        stack.copy().apply { stackSize = 1 },
                        SUMMON_SECONDS,
                    )
                sync()
                true
            }
        } else {
            processReaction(fluid, stack)
        }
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
            mode = BarrelMode.Empty
            outputFromCompost = false
            setInventorySlotContents(BARREL_OUTPUT, output.copy())
            reaction.mob?.let { barrelWorld?.spawnReactionMobs(it) }
        }
        return true
    }

    override fun updateEntity() {
        val world = barrelWorld ?: return
        if (world.isRemote) return
        tickCompost()
        getStackInSlot(BARREL_INPUT)?.let { input ->
            val remainder = vesselContainerRemainder(input)
            if ((remainder == null || input.stackSize == 1) && process(input)) {
                if (remainder != null) {
                    setInventorySlotContents(BARREL_INPUT, remainder)
                    inputIsRemainder = true
                } else {
                    decrStackSize(BARREL_INPUT, 1)
                }
            }
        }
        val current = mode
        if (current is BarrelMode.Summoning) {
            tickSummon(world, current)
            return
        }
        if (getStackInSlot(BARREL_INPUT) == null) world.collectRain(this)
        when (val active = mode) {
            is BarrelMode.Brewing -> startOrAdvanceBrewing(world, active.fluid, active.ticks)

            is BarrelMode.Curdling -> tickLiquidActive(world, active.fluid, active.ticks)

            is BarrelMode.Liquid -> tickLiquidActive(world, active.fluid, curdleTicks = 0)

            BarrelMode.Empty,
            is BarrelMode.Composting,
            is BarrelMode.Summoning -> Unit
        }
    }

    private fun tickCompost() {
        val compost = mode as? BarrelMode.Composting ?: return
        if (compost.fill < COMPOST_CAPACITY) return
        val previousTicks = compost.ticksRemaining
        compost.ticksRemaining -= efficiencyMultiplier
        if (compost.ticksRemaining <= 0) {
            val result = compost.product
            mode = BarrelMode.Empty
            outputFromCompost = true
            setInventorySlotContents(BARREL_OUTPUT, result)
        } else if (
            previousTicks / COMPOST_SYNC_TICKS != compost.ticksRemaining / COMPOST_SYNC_TICKS
        ) {
            sync()
        } else {
            markDirty()
        }
    }

    private fun tickLiquidActive(
        world: BarrelWorld,
        current: FluidStack,
        curdleTicks: Int,
    ) {
        val fluid = current.getFluid()
        val mixed = if (current.amount >= BUCKET_VOLUME) world.mixFluidAbove(fluid) else null
        val reacted =
            when {
                mixed != null -> {
                    mode = BarrelMode.Empty
                    outputFromCompost = false
                    setInventorySlotContents(BARREL_OUTPUT, ItemStack(mixed))
                    true
                }

                current.amount < BUCKET_VOLUME -> {
                    false
                }

                fluid === FluidRegistry.WATER && startOrAdvanceBrewing(world, current, 0) -> {
                    true
                }

                fluid.name == MILK_FLUID_NAME -> {
                    tickCurdling(world, current, curdleTicks)
                }

                else -> {
                    false
                }
            }
        if (
            !reacted &&
                FundamentumConfig.barrel.enableSeepage &&
                (getBlockType() as? CompostBarrel)?.canSeep == true
        ) {
            val drained = world.applySeepage(current.copy())
            if (drained > 0) {
                val remaining = current.amount - drained
                setLiquid(current.copy().apply { amount = remaining }.takeIf { remaining > 0 })
            }
        }
    }

    private fun startOrAdvanceBrewing(
        world: BarrelWorld,
        fluid: FluidStack,
        currentTicks: Int,
    ): Boolean {
        val witchWater = FluidRegistry.getFluid(WITCH_WATER_NAME)
        if (witchWater == null) {
            if (mode is BarrelMode.Brewing) {
                mode = BarrelMode.Liquid(fluid)
                sync()
            }
            return false
        }
        val nearbyMycelium = world.nearbyMycelium()
        if (nearbyMycelium > 0) world.maybeGrowMushroom()
        val step =
            VesselAlchemy.stepWitchWaterBrew(currentTicks, nearbyMycelium, efficiencyMultiplier)
        return when {
            step.completed -> {
                setLiquid(FluidStack(witchWater, BUCKET_VOLUME))
                true
            }

            step.ticks == 0 -> {
                if (mode is BarrelMode.Brewing) {
                    mode = BarrelMode.Liquid(fluid)
                    sync()
                }
                false
            }

            else -> {
                val brewing = mode as? BarrelMode.Brewing
                if (brewing != null) {
                    brewing.ticks = step.ticks
                } else {
                    mode = BarrelMode.Brewing(fluid, step.ticks)
                }
                if (step.progressChanged) sync() else markDirty()
                true
            }
        }
    }

    private fun tickCurdling(
        world: BarrelWorld,
        fluid: FluidStack,
        previousTicks: Int,
    ): Boolean {
        val nextTicks = if (world.isMyceliumBelow()) previousTicks + efficiencyMultiplier else 0
        if (nextTicks >= MILK_CURDLE_TICKS) {
            val slime = GameRegistry.findBlock("etfuturum", "slime")
            mode = BarrelMode.Empty
            outputFromCompost = false
            setInventorySlotContents(
                BARREL_OUTPUT,
                slime?.let(::ItemStack) ?: ItemStack(Items.slime_ball, SLIME_BLOCK_BALLS),
            )
            return true
        }
        if (nextTicks > 0) {
            val curdling = mode as? BarrelMode.Curdling
            if (curdling != null) {
                curdling.ticks = nextTicks
            } else {
                mode = BarrelMode.Curdling(fluid, nextTicks)
            }
        } else if (mode is BarrelMode.Curdling) {
            mode = BarrelMode.Liquid(fluid)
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
            BarrelMode.Empty -> {
                true
            }

            is BarrelMode.Liquid -> {
                current.fluid.getFluid() == fluid && current.fluid.amount < BUCKET_VOLUME
            }

            is BarrelMode.Composting,
            is BarrelMode.Brewing,
            is BarrelMode.Curdling,
            is BarrelMode.Summoning -> {
                false
            }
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
        val current = (mode as? BarrelMode.Liquid)?.fluid
        if (current != null && !current.isFluidEqual(resource)) return 0
        val present = current?.amount ?: 0
        val accepted = minOf(BUCKET_VOLUME - present, resource.amount)
        if (doFill && barrelWorld?.isRemote != true) {
            setLiquid(resource.copy().apply { amount = present + accepted })
        }
        return accepted
    }

    override fun canDrain(
        from: ForgeDirection?,
        fluid: Fluid?,
    ): Boolean {
        val current = drainableFluid(mode) ?: return false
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
        val current = drainableFluid(mode) ?: return null
        if (maxDrain <= 0) return null
        val amount = minOf(current.amount, maxDrain)
        if (doDrain && barrelWorld?.isRemote != true) {
            val remaining = current.amount - amount
            setLiquid(current.copy().apply { this.amount = remaining }.takeIf { remaining > 0 })
        }
        return current.copy().apply { this.amount = amount }
    }

    override fun getTankInfo(from: ForgeDirection?): Array<FluidTankInfo> =
        arrayOf(FluidTankInfo(liquid, BUCKET_VOLUME))

    private fun setLiquid(fluid: FluidStack?) {
        mode = if (fluid != null && fluid.amount > 0) BarrelMode.Liquid(fluid) else BarrelMode.Empty
        sync()
    }

    private fun tickSummon(
        world: BarrelWorld,
        summoning: BarrelMode.Summoning,
    ) {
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
                mode = BarrelMode.Empty
            }
        }
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setTag(STATE_TAG, writeBarrelMode(mode))
        if (inputIsRemainder) tag.setBoolean("InputRemainder", true)
        if (outputFromCompost && product != null) tag.setBoolean("OutputFromCompost", true)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        mode = readBarrelMode(tag.getCompoundTag(STATE_TAG))
        inputIsRemainder = tag.getBoolean("InputRemainder") && getStackInSlot(BARREL_INPUT) != null
        outputFromCompost = tag.getBoolean("OutputFromCompost") && product != null
    }
}

private fun drainableFluid(mode: BarrelMode): FluidStack? =
    when (mode) {
        is BarrelMode.Liquid -> mode.fluid
        is BarrelMode.Curdling -> mode.fluid
        else -> null
    }

private fun acceptsLiquidInput(
    fluid: FluidStack,
    stack: ItemStack,
): Boolean {
    if (fluid.amount < BUCKET_VOLUME) return false
    val summoningDoll = stack.item as? SummoningDoll
    return if (summoningDoll != null) {
        summoningDoll.acceptsFluid(fluid.getFluid().name)
    } else {
        VesselAlchemy.find(fluid, stack) != null
    }
}

private fun writeBarrelMode(mode: BarrelMode): NBTTagCompound =
    NBTTagCompound().apply {
        when (mode) {
            BarrelMode.Empty -> {
                setString("State", "empty")
            }

            is BarrelMode.Composting -> {
                setString("State", "composting")
                setInteger("CompostFill", mode.fill)
                setInteger("CompostTicks", mode.ticksRemaining)
                setTag("CompostProduct", mode.product.writeToNBT(NBTTagCompound()))
            }

            is BarrelMode.Liquid -> {
                setString("State", "liquid")
                setTag("Liquid", mode.fluid.writeToNBT(NBTTagCompound()))
            }

            is BarrelMode.Brewing -> {
                setString("State", "brewing")
                setTag("Liquid", mode.fluid.writeToNBT(NBTTagCompound()))
                setInteger("WitchWaterTicks", mode.ticks)
            }

            is BarrelMode.Curdling -> {
                setString("State", "curdling")
                setTag("Liquid", mode.fluid.writeToNBT(NBTTagCompound()))
                setInteger("MilkTicks", mode.ticks)
            }

            is BarrelMode.Summoning -> {
                setString("State", "summoning")
                setTag("Liquid", mode.fluid.writeToNBT(NBTTagCompound()))
                setTag("SummoningDoll", mode.doll.writeToNBT(NBTTagCompound()))
                setInteger("SummonSeconds", mode.remainingSeconds)
            }
        }
    }

private fun readBarrelMode(tag: NBTTagCompound): BarrelMode =
    when (tag.getString("State")) {
        "composting" -> readCompostingMode(tag)
        "liquid" -> readLiquidTag(tag)?.let(BarrelMode::Liquid) ?: BarrelMode.Empty
        "brewing" -> readBrewingMode(tag)
        "curdling" -> readCurdlingMode(tag)
        "summoning" -> readSummoningMode(tag)
        else -> BarrelMode.Empty
    }

private fun readCompostingMode(tag: NBTTagCompound): BarrelMode {
    val fill = tag.getInteger("CompostFill").coerceIn(0, COMPOST_CAPACITY)
    if (fill == 0) return BarrelMode.Empty
    val ticks =
        if (tag.hasKey("CompostTicks")) {
            tag.getInteger("CompostTicks").coerceIn(1, COMPOST_TICKS)
        } else {
            COMPOST_TICKS
        }
    val product =
        ItemStack.loadItemStackFromNBT(tag.getCompoundTag("CompostProduct"))
            ?: ItemStack(Blocks.dirt)
    return BarrelMode.Composting(fill, ticks, product)
}

private fun readLiquidTag(tag: NBTTagCompound): FluidStack? =
    FluidStack.loadFluidStackFromNBT(tag.getCompoundTag("Liquid"))
        ?.apply { amount = amount.coerceAtMost(BUCKET_VOLUME) }
        ?.takeIf { it.amount > 0 }

private fun readBrewingMode(tag: NBTTagCompound): BarrelMode {
    val fluid = readLiquidTag(tag) ?: return BarrelMode.Empty
    val ticks = tag.getInteger("WitchWaterTicks").coerceIn(0, WITCH_WATER_TICKS - 1)
    val fullWater = fluid.amount == BUCKET_VOLUME && fluid.getFluid() === FluidRegistry.WATER
    return if (fullWater && ticks > 0 && FluidRegistry.isFluidRegistered(WITCH_WATER_NAME)) {
        BarrelMode.Brewing(fluid, ticks)
    } else {
        BarrelMode.Liquid(fluid)
    }
}

private fun readCurdlingMode(tag: NBTTagCompound): BarrelMode {
    val fluid = readLiquidTag(tag) ?: return BarrelMode.Empty
    val ticks = tag.getInteger("MilkTicks").coerceIn(0, MILK_CURDLE_TICKS - 1)
    return if (
        fluid.amount == BUCKET_VOLUME && fluid.getFluid().name == MILK_FLUID_NAME && ticks > 0
    ) {
        BarrelMode.Curdling(fluid, ticks)
    } else {
        BarrelMode.Liquid(fluid)
    }
}

private fun readSummoningMode(tag: NBTTagCompound): BarrelMode {
    val fluid = readLiquidTag(tag) ?: return BarrelMode.Empty
    val doll =
        ItemStack.loadItemStackFromNBT(tag.getCompoundTag("SummoningDoll"))?.takeIf {
            it.item is SummoningDoll
        } ?: return BarrelMode.Liquid(fluid)
    val seconds = tag.getInteger("SummonSeconds").coerceIn(0, SUMMON_SECONDS)
    return BarrelMode.Summoning(fluid, doll, seconds)
}

private fun Block?.allowsBarrelFluid(fluid: Fluid): Boolean =
    (this as? CompostBarrel)?.acceptsHotFluids == true || fluid.temperature < HOT_FLUID_TEMPERATURE
