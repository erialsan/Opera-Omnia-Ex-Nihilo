package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemBucketMilk
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.network.NetworkManager
import net.minecraft.network.play.server.S35PacketUpdateTileEntity
import net.minecraft.world.EnumDifficulty
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.FluidTankInfo
import net.minecraftforge.fluids.IFluidHandler
import ooen.ProcessingVessel
import ooen.collectRainWater
import ooen.isEmptyBucket
import ooen.transmutatio.SaltBottle

internal const val WITCH_WATER_TICKS = 12_000
internal const val WITCH_WATER_SECONDS = WITCH_WATER_TICKS / 20
internal const val HOT_FLUID_TEMPERATURE = 301
private const val SUMMON_SECONDS = 30
private const val COMPOST_SYNC_TICKS = 10
private const val MILK_CURDLE_TICKS = 600
private const val SLIME_BLOCK_BALLS = 9

internal const val BARREL_INPUT = 0
internal const val BARREL_OUTPUT = 1

internal class BarrelContents : ProcessingVessel("tile.ooen.barrel.name", 2), IFluidHandler {
    var compostFill = 0
        private set

    private var compostTicks = COMPOST_TICKS
    private var compostProduct: ItemStack? = null
    private var milkTicks = 0
    val compostProgress: Int
        get() =
            if (compostFill == COMPOST_CAPACITY)
                (COMPOST_TICKS - compostTicks) * 100 / COMPOST_TICKS
            else 0

    private var brewTicks = 0
    private var ticksUntilCheck = 20
    private var storedLiquid: FluidStack? = null
    private var doll: ItemStack? = null
    private var remainingSeconds = 0

    val product: ItemStack?
        get() = getStackInSlot(BARREL_OUTPUT)

    val liquid: FluidStack?
        get() = storedLiquid?.copy()

    val witchWaterProgress: Int?
        get() = if (brewTicks > 0) brewTicks * 100 / WITCH_WATER_TICKS else null

    val summonSeconds: Int?
        get() = remainingSeconds.takeIf { doll != null }

    private val isOccupied: Boolean
        get() = product != null || doll != null || brewTicks > 0

    override fun setInventorySlotContents(
        slot: Int,
        stack: ItemStack?,
    ) {
        super.setInventorySlotContents(slot, stack)
        if (slot == BARREL_OUTPUT) sync()
    }

    override fun getAccessibleSlotsFromSide(side: Int): IntArray =
        if (side == ForgeDirection.DOWN.ordinal) {
            if (getStackInSlot(BARREL_INPUT)?.isBarrelRemainder() == true) {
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
            (slot == BARREL_OUTPUT || (slot == BARREL_INPUT && stack.isBarrelRemainder()))

    fun accepts(stack: ItemStack): Boolean {
        if (isOccupied || stack.stackSize <= 0) return false
        val fluid = liquid
        val summoningDoll = stack.item as? SummoningDoll
        return when {
            fluid == null ->
                compostFill < COMPOST_CAPACITY &&
                    PlantInputs.acceptsCompost(stack) &&
                    compostProduct?.isItemEqual(PlantInputs.compostProduct(stack)) != false
            summoningDoll != null -> summoningDoll.acceptsFluid(fluid.getFluid().name)
            stack.item is ItemBucketMilk && fluid.amount < BUCKET_VOLUME -> false
            else -> BarrelReactions.find(fluid, stack) != null
        }
    }

    fun process(stack: ItemStack): Boolean {
        if (!accepts(stack)) return false
        val fluid = liquid
        return when {
            fluid == null -> {
                compostProduct = PlantInputs.compostProduct(stack)
                compostFill =
                    (compostFill + PlantInputs.compostUnits(stack)).coerceAtMost(COMPOST_CAPACITY)
                if (compostFill == COMPOST_CAPACITY) compostTicks = COMPOST_TICKS
                sync()
                true
            }

            fluid.amount < BUCKET_VOLUME -> {
                false
            }

            stack.item is SummoningDoll -> {
                startSummoning(stack)
            }

            else -> {
                processReaction(fluid, stack)
            }
        }
    }

    private fun startSummoning(stack: ItemStack): Boolean {
        if (worldObj.difficultySetting == EnumDifficulty.PEACEFUL) return false
        doll = stack.copy().apply { stackSize = 1 }
        remainingSeconds = SUMMON_SECONDS
        ticksUntilCheck = 20
        sync()
        return true
    }

    private fun processReaction(
        fluid: FluidStack,
        stack: ItemStack,
    ): Boolean {
        val reaction = BarrelReactions.find(fluid, stack) ?: return false
        val outputFluid = reaction.liquid
        if (outputFluid != null) {
            setLiquid(FluidStack(outputFluid, BUCKET_VOLUME))
        } else {
            val output = reaction.output(stack.itemDamage) ?: return false
            finishReaction(output)
            reaction.mob?.let {
                worldObj.spawnBarrelReactionMobs(xCoord, yCoord, zCoord, it)
            }
        }
        return true
    }

    private fun finishReaction(output: ItemStack) {
        storedLiquid = null
        brewTicks = 0
        setInventorySlotContents(BARREL_OUTPUT, output.copy())
    }

    override fun updateEntity() {
        if (worldObj.isRemote) return
        if (compostFill == COMPOST_CAPACITY) {
            compostTicks -= efficiencyMultiplier
            if (compostTicks <= 0) {
                compostFill = 0
                setInventorySlotContents(BARREL_OUTPUT, compostProduct ?: ItemStack(Blocks.dirt))
                compostProduct = null
            } else if (compostTicks % COMPOST_SYNC_TICKS == 0) {
                sync()
            } else {
                markDirty()
            }
        }
        getStackInSlot(BARREL_INPUT)?.let { input ->
            if (process(input)) {
                val remainder = barrelContainerRemainder(input)
                if (remainder != null) {
                    setInventorySlotContents(BARREL_INPUT, remainder)
                } else {
                    decrStackSize(BARREL_INPUT, 1)
                }
            }
        }
        (doll?.item as? SummoningDoll)?.let { pendingDoll ->
            if (--ticksUntilCheck <= 0) {
                ticksUntilCheck = 20
                tickSummon(pendingDoll)
            }
            return
        }
        if (getStackInSlot(BARREL_INPUT) == null) {
            collectRainWater(this, worldObj, xCoord, yCoord, zCoord)
        }
        tickLiquid()
    }

    private fun tickLiquid() {
        val current = storedLiquid ?: return
        if (current.amount >= BUCKET_VOLUME) {
            val fluid = current.getFluid()
            if (brewTicks == 0) {
                val output = worldObj.mixWithBarrelFluid(fluid, xCoord, yCoord + 1, zCoord)
                if (output != null) {
                    finishReaction(ItemStack(output))
                    return
                }
            }
            if (fluid === FluidRegistry.WATER) brewWitchWater()
            if (fluid.name == MILK_FLUID_NAME) {
                val previous = milkTicks
                milkTicks =
                    if (worldObj.getBlock(xCoord, yCoord - 1, zCoord) === Blocks.mycelium) {
                        milkTicks + efficiencyMultiplier
                    } else {
                        0
                    }
                if (milkTicks >= MILK_CURDLE_TICKS) {
                    val slime = GameRegistry.findBlock("etfuturum", "slime")
                    milkTicks = 0
                    finishReaction(
                        slime?.let(::ItemStack) ?: ItemStack(Items.slime_ball, SLIME_BLOCK_BALLS)
                    )
                }
                if (milkTicks != previous) markDirty()
            }
        }
        if (brewTicks == 0 && (getBlockType() as? CompostBarrel)?.canSeep == true) {
            worldObj.applyBarrelSeepage(this, xCoord, yCoord, zCoord)
        }
    }

    private fun brewWitchWater() {
        val witchWater = FluidRegistry.getFluid(WITCH_WATER_NAME) ?: return
        val nearbyMycelium = worldObj.witchWaterBrewRate(xCoord, yCoord, zCoord)
        if (nearbyMycelium == 0) {
            if (brewTicks > 0) {
                brewTicks = 0
                sync()
            }
            return
        }
        val previous = witchWaterProgress
        brewTicks += nearbyMycelium * efficiencyMultiplier
        if (brewTicks >= WITCH_WATER_TICKS) {
            setLiquid(FluidStack(witchWater, BUCKET_VOLUME))
        } else if (previous != witchWaterProgress) {
            sync()
        } else {
            markDirty()
        }
    }

    override fun canFill(
        from: ForgeDirection?,
        fluid: Fluid?,
    ): Boolean {
        if (fluid == null || !getBlockType().allowsBarrelFluid(fluid) || isOccupied) return false
        val current = liquid
        return if (current == null) {
            compostFill == 0
        } else {
            current.getFluid() == fluid && current.amount < BUCKET_VOLUME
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
        val current = liquid
        if (current != null && !current.isFluidEqual(resource)) return 0
        val present = current?.amount ?: 0
        val accepted = minOf(BUCKET_VOLUME - present, resource.amount)
        if (doFill && !worldObj.isRemote) {
            setLiquid(resource.copy().apply { amount = present + accepted })
        }
        return accepted
    }

    override fun canDrain(
        from: ForgeDirection?,
        fluid: Fluid?,
    ): Boolean =
        doll == null &&
            brewTicks == 0 &&
            liquid?.let { fluid == null || it.getFluid() == fluid } == true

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
        val current = liquid ?: return null
        if (maxDrain <= 0 || doll != null || brewTicks > 0) return null
        val amount = minOf(current.amount, maxDrain)
        if (doDrain && !worldObj.isRemote) {
            val remaining = current.amount - amount
            setLiquid(current.copy().apply { this.amount = remaining }.takeIf { remaining > 0 })
        }
        return current.apply { this.amount = amount }
    }

    override fun getTankInfo(from: ForgeDirection?): Array<FluidTankInfo> =
        arrayOf(FluidTankInfo(liquid, BUCKET_VOLUME))

    private fun setLiquid(fluid: FluidStack?) {
        storedLiquid = fluid
        brewTicks = 0
        milkTicks = 0
        sync()
    }

    private fun tickSummon(doll: SummoningDoll) {
        val world = worldObj
        if (world.difficultySetting == EnumDifficulty.PEACEFUL) return
        if (remainingSeconds > 0) {
            remainingSeconds = (remainingSeconds - efficiencyMultiplier).coerceAtLeast(0)
            sync()
        }
        if (remainingSeconds <= 0 && world.spawnBarrelDoll(xCoord, yCoord, zCoord, doll)) {
            this.doll = null
            if (world.getTileEntity(xCoord, yCoord, zCoord) === this) setLiquid(null)
        }
    }

    private fun sync() {
        markDirty()
        worldObj.markBlockForUpdate(xCoord, yCoord, zCoord)
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setInteger("WitchWaterTicks", brewTicks)
        storedLiquid?.let { tag.setTag("Liquid", it.writeToNBT(NBTTagCompound())) }
            ?: tag.removeTag("Liquid")
        tag.setInteger("CompostFill", compostFill)
        val compost = compostProduct
        if (compost == null) tag.removeTag("CompostProduct")
        else tag.setTag("CompostProduct", compost.writeToNBT(NBTTagCompound()))
        tag.setInteger("MilkTicks", milkTicks)
        doll?.let { tag.setTag("SummoningDoll", it.writeToNBT(NBTTagCompound())) }
            ?: tag.removeTag("SummoningDoll")
        tag.setInteger("SummonSeconds", remainingSeconds)
        tag.setInteger("CompostTicks", compostTicks)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        compostFill = tag.getInteger("CompostFill").coerceIn(0, COMPOST_CAPACITY)
        storedLiquid =
            FluidStack.loadFluidStackFromNBT(tag.getCompoundTag("Liquid"))
                ?.apply { amount = amount.coerceAtMost(BUCKET_VOLUME) }
                ?.takeIf { it.amount > 0 }
        compostProduct =
            if (compostFill == 0) null
            else
                ItemStack.loadItemStackFromNBT(tag.getCompoundTag("CompostProduct"))
                    ?: ItemStack(Blocks.dirt)
        milkTicks =
            if (storedLiquid?.getFluid()?.name == MILK_FLUID_NAME)
                tag.getInteger("MilkTicks").coerceIn(0, MILK_CURDLE_TICKS - 1)
            else 0
        val brewingWater = storedLiquid?.takeIf { it.amount == BUCKET_VOLUME }?.getFluid()
        brewTicks =
            if (brewingWater == FluidRegistry.WATER) {
                tag.getInteger("WitchWaterTicks").coerceIn(0, WITCH_WATER_TICKS - 1)
            } else {
                0
            }
        doll =
            ItemStack.loadItemStackFromNBT(tag.getCompoundTag("SummoningDoll"))?.takeIf {
                it.item is SummoningDoll
            }
        remainingSeconds = tag.getInteger("SummonSeconds").coerceIn(0, SUMMON_SECONDS)
        compostTicks =
            if (tag.hasKey("CompostTicks")) {
                tag.getInteger("CompostTicks").coerceIn(1, COMPOST_TICKS)
            } else {
                COMPOST_TICKS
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

private fun Block?.allowsBarrelFluid(fluid: Fluid): Boolean =
    (this as? CompostBarrel)?.acceptsHotFluids == true || fluid.temperature < HOT_FLUID_TEMPERATURE

internal fun barrelContainerRemainder(stack: ItemStack): ItemStack? =
    when {
        stack.item === Items.milk_bucket -> ItemStack(Items.bucket)
        stack.item is ItemBucketMilk ||
            stack.item === Items.mushroom_stew ||
            stack.item === SaltBottle -> stack.item.getContainerItem(stack)
        else -> null
    }

private fun ItemStack.isBarrelRemainder(): Boolean =
    isEmptyBucket() || item === Items.bowl || item === Items.glass_bottle
