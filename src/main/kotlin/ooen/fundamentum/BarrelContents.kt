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
import ooen.vessel.*

internal const val HOT_FLUID_TEMPERATURE = 301
private val SUMMON_SECONDS: Int
    get() = FundamentumConfig.barrel.summonSeconds
private const val COMPOST_SYNC_TICKS = 10
private val MILK_CURDLE_TICKS: Int
    get() = FundamentumConfig.barrel.milkCurdleTicks
private const val SLIME_BLOCK_BALLS = 9
private const val STATE_TAG = "BarrelState"

internal const val BARREL_INPUT = VESSEL_INPUT
internal const val BARREL_OUTPUT = VESSEL_OUTPUT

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

internal class BarrelContents : ProcessingVessel("tile.ooen.barrel.name") {
    private var activeState: BarrelState = BarrelState.Empty
    private var summonTicksUntilCheck = 20
    private var outputFromCompost = false

    val state: BarrelState
        get() {
            product?.let {
                return BarrelState.Solid(it)
            }
            return when (val current = activeState) {
                BarrelState.Empty,
                is BarrelState.Solid -> current

                is BarrelState.Composting -> current

                is BarrelState.Liquid -> BarrelState.Liquid(current.fluid.copy())

                is BarrelState.Brewing -> BarrelState.Brewing(current.fluid.copy(), current.ticks)

                is BarrelState.Curdling -> BarrelState.Curdling(current.fluid.copy(), current.ticks)

                is BarrelState.Summoning ->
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
        get() = (activeState as? BarrelState.Composting)?.fill ?: 0

    val compostProgress: Int
        get() = (activeState as? BarrelState.Composting)?.progress ?: 0

    val liquid: FluidStack?
        get() =
            when (val current = activeState) {
                is BarrelState.Liquid -> current.fluid.copy()

                is BarrelState.Brewing -> current.fluid.copy()

                is BarrelState.Curdling -> current.fluid.copy()

                is BarrelState.Summoning -> current.fluid.copy()

                BarrelState.Empty,
                is BarrelState.Composting,
                is BarrelState.Solid -> null
            }

    val witchWaterProgress: Int?
        get() =
            (activeState as? BarrelState.Brewing)?.let {
                VesselAlchemy.witchWaterProgress(it.ticks)
            }

    val summonSeconds: Int?
        get() = (activeState as? BarrelState.Summoning)?.remainingSeconds

    internal val isCompostOutput: Boolean
        get() = outputFromCompost && product != null

    override fun setInventorySlotContents(
        slot: Int,
        stack: ItemStack?,
    ) {
        if (slot == BARREL_OUTPUT && (stack == null || stack.stackSize <= 0)) {
            outputFromCompost = false
        }
        super.setInventorySlotContents(slot, stack)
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

    override fun accepts(stack: ItemStack): Boolean {
        if (product != null || stack.stackSize <= 0) return false
        return when (val current = activeState) {
            BarrelState.Empty -> {
                PlantInputs.acceptsCompost(stack)
            }

            is BarrelState.Composting -> {
                current.fill < COMPOST_CAPACITY &&
                    PlantInputs.acceptsCompost(stack) &&
                    current.product.isItemEqual(PlantInputs.compostProduct(stack))
            }

            is BarrelState.Liquid -> {
                acceptsLiquidInput(current.fluid, stack)
            }

            is BarrelState.Curdling -> {
                acceptsLiquidInput(current.fluid, stack)
            }

            is BarrelState.Brewing,
            is BarrelState.Summoning,
            is BarrelState.Solid -> {
                false
            }
        }
    }

    override fun processInput(stack: ItemStack): Boolean = process(stack)

    fun process(stack: ItemStack): Boolean {
        if (!accepts(stack)) return false
        return when (val current = activeState) {
            BarrelState.Empty -> {
                val fill = PlantInputs.compostUnits(stack).coerceAtMost(COMPOST_CAPACITY)
                activeState =
                    BarrelState.Composting(fill, COMPOST_TICKS, PlantInputs.compostProduct(stack))
                sync()
                true
            }

            is BarrelState.Composting -> {
                val nextFill =
                    (current.fill + PlantInputs.compostUnits(stack)).coerceAtMost(COMPOST_CAPACITY)
                val nextTicks =
                    if (nextFill == COMPOST_CAPACITY) COMPOST_TICKS else current.ticksRemaining
                activeState = current.copy(fill = nextFill, ticksRemaining = nextTicks)
                sync()
                true
            }

            is BarrelState.Liquid -> {
                processLiquidInput(current.fluid, stack)
            }

            is BarrelState.Curdling -> {
                processLiquidInput(current.fluid, stack)
            }

            is BarrelState.Brewing,
            is BarrelState.Summoning,
            is BarrelState.Solid -> {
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
            val world = vesselWorld
            if (world == null || world.isPeaceful) {
                false
            } else {
                activeState =
                    BarrelState.Summoning(
                        fluid.copy(),
                        stack.copy().apply { stackSize = 1 },
                        SUMMON_SECONDS,
                    )
                summonTicksUntilCheck = 20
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
            activeState = BarrelState.Empty
            outputFromCompost = false
            setInventorySlotContents(BARREL_OUTPUT, output.copy())
            reaction.mob?.let { vesselWorld?.spawnReactionMobs(it) }
        }
        return true
    }

    override fun updateEntity() {
        val world = vesselWorld ?: return
        if (world.isRemote) return
        tickCompost()
        processBufferedInput()
        val current = activeState
        if (current is BarrelState.Summoning) {
            tickSummon(world, current)
            return
        }
        if (getStackInSlot(BARREL_INPUT) == null) world.collectRain(this)
        when (val active = activeState) {
            is BarrelState.Brewing -> startOrAdvanceBrewing(world, active.fluid, active.ticks)

            is BarrelState.Curdling -> tickLiquidActive(world, active.fluid, active.ticks)

            is BarrelState.Liquid -> tickLiquidActive(world, active.fluid, curdleTicks = 0)

            BarrelState.Empty,
            is BarrelState.Composting,
            is BarrelState.Summoning,
            is BarrelState.Solid -> Unit
        }
    }

    private fun tickCompost() {
        val compost = activeState as? BarrelState.Composting ?: return
        if (compost.fill < COMPOST_CAPACITY) return
        val nextTicks = compost.ticksRemaining - efficiencyMultiplier
        if (nextTicks <= 0) {
            activeState = BarrelState.Empty
            outputFromCompost = true
            setInventorySlotContents(BARREL_OUTPUT, compost.product)
        } else {
            activeState = compost.copy(ticksRemaining = nextTicks)
            if (compost.ticksRemaining / COMPOST_SYNC_TICKS != nextTicks / COMPOST_SYNC_TICKS) {
                sync()
            } else {
                markDirty()
            }
        }
    }

    private fun tickLiquidActive(
        world: VesselWorld,
        current: FluidStack,
        curdleTicks: Int,
    ) {
        val fluid = current.getFluid()
        val mixed =
            if (current.amount >= BUCKET_VOLUME) {
                world.mixFluidAbove(VesselKind.BARREL, fluid)
            } else {
                null
            }
        val reacted =
            when {
                mixed != null -> {
                    activeState = BarrelState.Empty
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
                (tileBlock as? CompostBarrel)?.canSeep == true
        ) {
            val drained = world.applySeepage(current.copy())
            if (drained > 0) {
                val remaining = current.amount - drained
                setLiquid(current.copy().apply { amount = remaining }.takeIf { remaining > 0 })
            }
        }
    }

    private fun startOrAdvanceBrewing(
        world: VesselWorld,
        fluid: FluidStack,
        currentTicks: Int,
    ): Boolean =
        when (val outcome = advanceWitchWaterBrewing(world, currentTicks)) {
            WitchWaterBrewOutcome.Idle -> {
                if (activeState is BarrelState.Brewing) {
                    activeState = BarrelState.Liquid(fluid)
                    sync()
                }
                false
            }

            is WitchWaterBrewOutcome.Completed -> {
                setLiquid(FluidStack(outcome.witchWater, BUCKET_VOLUME))
                true
            }

            is WitchWaterBrewOutcome.Advanced -> {
                activeState = BarrelState.Brewing(fluid, outcome.ticks)
                if (outcome.progressChanged) sync() else markDirty()
                true
            }
        }

    private fun tickCurdling(
        world: VesselWorld,
        fluid: FluidStack,
        previousTicks: Int,
    ): Boolean {
        val nextTicks =
            if (world.blockBelow.block === Blocks.mycelium) {
                previousTicks + efficiencyMultiplier
            } else {
                0
            }
        if (nextTicks >= MILK_CURDLE_TICKS) {
            val slime = GameRegistry.findBlock("etfuturum", "slime")
            activeState = BarrelState.Empty
            outputFromCompost = false
            setInventorySlotContents(
                BARREL_OUTPUT,
                slime?.let(::ItemStack) ?: ItemStack(Items.slime_ball, SLIME_BLOCK_BALLS),
            )
            return true
        }
        if (nextTicks > 0) {
            activeState = BarrelState.Curdling(fluid, nextTicks)
        } else if (activeState is BarrelState.Curdling) {
            activeState = BarrelState.Liquid(fluid)
        }
        if (nextTicks != previousTicks) markDirty()
        return false
    }

    override fun canFill(
        from: ForgeDirection?,
        fluid: Fluid?,
    ): Boolean {
        if (fluid == null || !tileBlock.allowsBarrelFluid(fluid) || product != null) {
            return false
        }
        return when (val current = activeState) {
            BarrelState.Empty -> {
                true
            }

            is BarrelState.Liquid -> {
                current.fluid.getFluid() == fluid && current.fluid.amount < BUCKET_VOLUME
            }

            is BarrelState.Composting,
            is BarrelState.Brewing,
            is BarrelState.Curdling,
            is BarrelState.Summoning,
            is BarrelState.Solid -> {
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
        val current = (activeState as? BarrelState.Liquid)?.fluid
        if (current != null && !current.isFluidEqual(resource)) return 0
        val present = current?.amount ?: 0
        val accepted = minOf(BUCKET_VOLUME - present, resource.amount)
        if (doFill && vesselWorld?.isRemote != true) {
            setLiquid(resource.copy().apply { amount = present + accepted })
        }
        return accepted
    }

    override fun canDrain(
        from: ForgeDirection?,
        fluid: Fluid?,
    ): Boolean {
        val current = drainableFluid(activeState) ?: return false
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
        val current = drainableFluid(activeState) ?: return null
        if (maxDrain <= 0) return null
        val amount = minOf(current.amount, maxDrain)
        if (doDrain && vesselWorld?.isRemote != true) {
            val remaining = current.amount - amount
            setLiquid(current.copy().apply { this.amount = remaining }.takeIf { remaining > 0 })
        }
        return current.copy().apply { this.amount = amount }
    }

    override fun getTankInfo(from: ForgeDirection?): Array<FluidTankInfo> =
        arrayOf(FluidTankInfo(liquid, BUCKET_VOLUME))

    private fun setLiquid(fluid: FluidStack?) {
        activeState =
            if (fluid != null && fluid.amount > 0) {
                BarrelState.Liquid(fluid)
            } else {
                BarrelState.Empty
            }
        sync()
    }

    private fun tickSummon(
        world: VesselWorld,
        summoning: BarrelState.Summoning,
    ) {
        val doll = summoning.doll.item as? SummoningDoll ?: return
        if (--summonTicksUntilCheck > 0) return
        summonTicksUntilCheck = 20
        if (world.isPeaceful) return
        var remaining = summoning.remainingSeconds
        if (remaining > 0) {
            remaining = (remaining - efficiencyMultiplier).coerceAtLeast(0)
            activeState = summoning.copy(remainingSeconds = remaining)
            sync()
        }
        if (remaining <= 0 && world.spawnMob(doll.entityName)) {
            if (world.isTilePresent(this)) {
                setLiquid(null)
            } else {
                activeState = BarrelState.Empty
            }
        }
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setTag(STATE_TAG, writeBarrelState(activeState))
        if (outputFromCompost && product != null) tag.setBoolean("OutputFromCompost", true)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        activeState = readBarrelState(tag.getCompoundTag(STATE_TAG))
        summonTicksUntilCheck = 20
        outputFromCompost = tag.getBoolean("OutputFromCompost") && product != null
    }
}

private fun drainableFluid(state: BarrelState): FluidStack? =
    when (state) {
        is BarrelState.Liquid -> state.fluid
        is BarrelState.Curdling -> state.fluid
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

private fun writeBarrelState(state: BarrelState): NBTTagCompound =
    NBTTagCompound().apply {
        when (state) {
            BarrelState.Empty,
            is BarrelState.Solid -> {
                setString("State", "empty")
            }

            is BarrelState.Composting -> {
                setString("State", "composting")
                setInteger("CompostFill", state.fill)
                setInteger("CompostTicks", state.ticksRemaining)
                setTag("CompostProduct", state.product.writeToNBT(NBTTagCompound()))
            }

            is BarrelState.Liquid -> {
                setString("State", "liquid")
                setTag("Liquid", state.fluid.writeToNBT(NBTTagCompound()))
            }

            is BarrelState.Brewing -> {
                setString("State", "brewing")
                setTag("Liquid", state.fluid.writeToNBT(NBTTagCompound()))
                setInteger("WitchWaterTicks", state.ticks)
            }

            is BarrelState.Curdling -> {
                setString("State", "curdling")
                setTag("Liquid", state.fluid.writeToNBT(NBTTagCompound()))
                setInteger("MilkTicks", state.ticks)
            }

            is BarrelState.Summoning -> {
                setString("State", "summoning")
                setTag("Liquid", state.fluid.writeToNBT(NBTTagCompound()))
                setTag("SummoningDoll", state.doll.writeToNBT(NBTTagCompound()))
                setInteger("SummonSeconds", state.remainingSeconds)
            }
        }
    }

private fun readBarrelState(tag: NBTTagCompound): BarrelState =
    when (tag.getString("State")) {
        "composting" -> readCompostingState(tag)
        "liquid" -> readLiquidTag(tag)?.let(BarrelState::Liquid) ?: BarrelState.Empty
        "brewing" -> readBrewingState(tag)
        "curdling" -> readCurdlingState(tag)
        "summoning" -> readSummoningState(tag)
        else -> BarrelState.Empty
    }

private fun readCompostingState(tag: NBTTagCompound): BarrelState {
    val fill = tag.getInteger("CompostFill").coerceIn(0, COMPOST_CAPACITY)
    if (fill == 0) return BarrelState.Empty
    val ticks =
        if (tag.hasKey("CompostTicks")) {
            tag.getInteger("CompostTicks").coerceIn(1, COMPOST_TICKS)
        } else {
            COMPOST_TICKS
        }
    val product =
        ItemStack.loadItemStackFromNBT(tag.getCompoundTag("CompostProduct"))
            ?: ItemStack(Blocks.dirt)
    return BarrelState.Composting(fill, ticks, product)
}

private fun readLiquidTag(tag: NBTTagCompound): FluidStack? =
    FluidStack.loadFluidStackFromNBT(tag.getCompoundTag("Liquid"))
        ?.apply { amount = amount.coerceAtMost(BUCKET_VOLUME) }
        ?.takeIf { it.amount > 0 }

private fun readBrewingState(tag: NBTTagCompound): BarrelState {
    val fluid = readLiquidTag(tag) ?: return BarrelState.Empty
    val ticks = tag.getInteger("WitchWaterTicks").coerceIn(0, WITCH_WATER_TICKS - 1)
    val fullWater = fluid.amount == BUCKET_VOLUME && fluid.getFluid() === FluidRegistry.WATER
    return if (fullWater && ticks > 0 && FluidRegistry.isFluidRegistered(WITCH_WATER_NAME)) {
        BarrelState.Brewing(fluid, ticks)
    } else {
        BarrelState.Liquid(fluid)
    }
}

private fun readCurdlingState(tag: NBTTagCompound): BarrelState {
    val fluid = readLiquidTag(tag) ?: return BarrelState.Empty
    val ticks = tag.getInteger("MilkTicks").coerceIn(0, MILK_CURDLE_TICKS - 1)
    return if (
        fluid.amount == BUCKET_VOLUME && fluid.getFluid().name == MILK_FLUID_NAME && ticks > 0
    ) {
        BarrelState.Curdling(fluid, ticks)
    } else {
        BarrelState.Liquid(fluid)
    }
}

private fun readSummoningState(tag: NBTTagCompound): BarrelState {
    val fluid = readLiquidTag(tag) ?: return BarrelState.Empty
    val doll =
        ItemStack.loadItemStackFromNBT(tag.getCompoundTag("SummoningDoll"))?.takeIf {
            it.item is SummoningDoll
        } ?: return BarrelState.Liquid(fluid)
    val seconds = tag.getInteger("SummonSeconds").coerceIn(0, SUMMON_SECONDS)
    return BarrelState.Summoning(fluid, doll, seconds)
}

private fun Block?.allowsBarrelFluid(fluid: Fluid): Boolean =
    (this as? CompostBarrel)?.acceptsHotFluids == true || fluid.temperature < HOT_FLUID_TEMPERATURE
