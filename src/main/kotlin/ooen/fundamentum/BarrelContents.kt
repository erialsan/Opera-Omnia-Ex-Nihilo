package ooen.fundamentum

import net.minecraft.block.Block
import net.minecraft.entity.EntityList
import net.minecraft.entity.EntityLiving
import net.minecraft.entity.monster.EntitySlime
import net.minecraft.init.Blocks
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.network.NetworkManager
import net.minecraft.network.play.server.S35PacketUpdateTileEntity
import net.minecraft.util.MathHelper
import net.minecraft.world.EnumDifficulty
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.FluidTankInfo
import net.minecraftforge.fluids.IFluidBlock
import net.minecraftforge.fluids.IFluidHandler
import ooen.ProcessingInventory

internal const val WITCH_WATER_TICKS = 12_000
internal const val WITCH_WATER_SECONDS = WITCH_WATER_TICKS / 20
private const val SUMMON_SECONDS = 30

internal const val BARREL_INPUT = 0
internal const val BARREL_OUTPUT = 1

internal class BarrelContents : ProcessingInventory("tile.ooen.barrel.name", 2), IFluidHandler {
    private var initialized = false
    private var compostFill = 0
    private var compostTicks = COMPOST_TICKS
    private var brewTicks = 0
    private var ticksUntilCheck = 20
    private var storedLiquid: FluidStack? = null
    private var doll: ItemStack? = null
    private var remainingSeconds = 0

    private var legacyFluidName: String? = null
    private var legacyProduct: ItemStack? = null

    val product: ItemStack?
        get() = getStackInSlot(BARREL_OUTPUT)

    val liquid: FluidStack?
        get() {
            initialize()
            return storedLiquid?.copy()
        }

    val fillState: Int
        get() {
            initialize()
            if (product != null) return BARREL_EXTRA_PRODUCT
            return storedLiquid?.getFluid()?.let { barrelLiquid(it.name) } ?: compostFill
        }

    val witchWaterProgress: Int?
        get() = if (brewTicks > 0) brewTicks * 100 / WITCH_WATER_TICKS else null

    val summonSeconds: Int?
        get() = remainingSeconds.takeIf { doll != null }

    // Older saves kept the compost level and several finished recipes in block metadata.
    fun initialize(metadata: Int = getBlockMetadata()) {
        if (initialized) return
        initialized = true
        compostFill = metadata.takeIf { it in 1..COMPOST_CAPACITY } ?: 0
        val output = legacyProduct ?: barrelProduct(metadata)
        if (output != null) {
            super.setInventorySlotContents(BARREL_OUTPUT, output)
        } else {
            val fluid =
                when (metadata) {
                    BARREL_LAVA -> FluidRegistry.LAVA
                    BARREL_WATER ->
                        when {
                            legacyFluidName != null -> FluidRegistry.getFluid(legacyFluidName)
                            brewTicks >= WITCH_WATER_TICKS ->
                                FluidRegistry.getFluid(WITCH_WATER_NAME)
                            else -> FluidRegistry.WATER
                        }
                    else -> null
                }
            storedLiquid = fluid?.let { FluidStack(it, BUCKET_VOLUME) }
        }
        if (storedLiquid?.getFluid() != FluidRegistry.WATER) brewTicks = 0
        legacyFluidName = null
        legacyProduct = null
    }

    override fun getStackInSlot(slot: Int): ItemStack? {
        initialize()
        return super.getStackInSlot(slot)
    }

    override fun setInventorySlotContents(slot: Int, stack: ItemStack?) {
        initialize()
        super.setInventorySlotContents(slot, stack)
        if (slot == BARREL_OUTPUT) sync()
    }

    override fun getAccessibleSlotsFromSide(side: Int): IntArray =
        if (side == ForgeDirection.DOWN.ordinal) intArrayOf(BARREL_OUTPUT)
        else intArrayOf(BARREL_INPUT)

    override fun isItemValidForSlot(slot: Int, stack: ItemStack): Boolean =
        slot == BARREL_INPUT && accepts(stack)

    override fun canInsertItem(slot: Int, stack: ItemStack, side: Int): Boolean =
        side != ForgeDirection.DOWN.ordinal && isItemValidForSlot(slot, stack)

    override fun canExtractItem(slot: Int, stack: ItemStack, side: Int): Boolean =
        slot == BARREL_OUTPUT && side == ForgeDirection.DOWN.ordinal

    fun accepts(stack: ItemStack): Boolean {
        if (stack.stackSize <= 0 || product != null || doll != null || brewTicks > 0) return false
        val fluid = liquid
        if (fluid == null) {
            return compostFill < COMPOST_CAPACITY && PlantInputs.accepts(stack)
        }
        val summoningDoll = stack.item as? SummoningDoll
        return if (summoningDoll != null) summoningDoll.fluidName == fluid.getFluid().name
        else reaction(fluid, stack) != null || extraOutput(fluid, stack) != null
    }

    fun process(stack: ItemStack): Boolean {
        if (!accepts(stack)) return false
        val fluid = liquid
        if (fluid == null) {
            compostFill++
            if (compostFill == COMPOST_CAPACITY) compostTicks = COMPOST_TICKS
            sync()
            return true
        }
        if (fluid.amount < BUCKET_VOLUME) return false
        if (stack.item is SummoningDoll) {
            if (worldObj.difficultySetting == EnumDifficulty.PEACEFUL) return false
            doll = stack.copy().apply { stackSize = 1 }
            remainingSeconds = SUMMON_SECONDS
            ticksUntilCheck = 20
            sync()
            return true
        }
        val reaction = reaction(fluid, stack)
        val outputFluid = reaction?.liquid
        if (outputFluid != null) {
            setLiquid(FluidStack(outputFluid, BUCKET_VOLUME))
            return true
        }
        val output = reaction?.output(stack.itemDamage) ?: extraOutput(fluid, stack) ?: return false
        finishReaction(output)
        reaction?.spawn?.let(::spawnReactionMobs)
        return true
    }

    private fun reaction(fluid: FluidStack, stack: ItemStack): BarrelReactions.Reaction? =
        BarrelReactions.entries.firstOrNull { it.fluid == fluid.getFluid() && it.matches(stack) }

    private fun extraOutput(fluid: FluidStack, stack: ItemStack): ItemStack? =
        extraBarrelReactions
            .firstOrNull {
                it.liquid == barrelLiquid(fluid.getFluid().name) && it.ingredient.isItemEqual(stack)
            }
            ?.output

    private fun finishReaction(output: ItemStack) {
        storedLiquid = null
        brewTicks = 0
        setInventorySlotContents(BARREL_OUTPUT, output.copy())
    }

    private fun spawnReactionMobs(name: String) {
        val world = worldObj
        if (world.difficultySetting == EnumDifficulty.PEACEFUL) return
        repeat(4) {
            val mob = EntityList.createEntityByName(name, world) as? EntityLiving ?: return
            if (mob is EntitySlime) {
                val tag = NBTTagCompound().also(mob::writeEntityToNBT)
                tag.setInteger("Size", 0)
                mob.readEntityFromNBT(tag)
                mob.health = mob.maxHealth
            }
            fun offset(base: Int, center: Double): Int =
                MathHelper.floor_double(
                    base + (world.rand.nextDouble() - world.rand.nextDouble()) * 4 + center
                )
            val x = offset(xCoord, 0.5)
            val y = offset(yCoord, 0.0)
            val z = offset(zCoord, 0.5)
            if (y !in 0 until world.height || !world.blockExists(x, y, z)) return@repeat
            mob.setPosition(x.toDouble(), y.toDouble(), z.toDouble())
            if (
                world.getCollidingBoundingBoxes(mob, mob.boundingBox).isEmpty() &&
                    world.spawnEntityInWorld(mob)
            ) {
                world.playAuxSFX(2004, xCoord, yCoord, zCoord, 0)
                mob.spawnExplosionParticle()
            }
        }
    }

    override fun updateEntity() {
        if (worldObj.isRemote) return
        initialize()
        if (compostFill == COMPOST_CAPACITY) {
            if (--compostTicks <= 0) finishCompost() else markDirty()
        }
        getStackInSlot(BARREL_INPUT)?.let { if (process(it)) decrStackSize(BARREL_INPUT, 1) }
        val pendingDoll = doll?.item as? SummoningDoll
        if (pendingDoll != null) {
            if (--ticksUntilCheck <= 0) {
                ticksUntilCheck = 20
                tickSummon(pendingDoll)
            }
            return
        }
        val current = storedLiquid ?: return
        if (current.amount < BUCKET_VOLUME) return
        val fluid = current.getFluid()
        if (brewTicks == 0) {
            val above = fluidAt(worldObj.getBlock(xCoord, yCoord + 1, zCoord))
            val output =
                when {
                    fluid == FluidRegistry.WATER && above == FluidRegistry.LAVA ->
                        Blocks.cobblestone
                    fluid == FluidRegistry.LAVA && above == FluidRegistry.WATER -> Blocks.obsidian
                    else -> null
                }
            if (output != null) {
                finishReaction(ItemStack(output))
                return
            }
        }
        if (fluid == FluidRegistry.WATER) brewWitchWater()
    }

    private fun brewWitchWater() {
        val witchWater = FluidRegistry.getFluid(WITCH_WATER_NAME) ?: return
        val world = worldObj
        var nearbyMycelium = 0
        for (x in xCoord - 2..xCoord + 2) {
            for (z in zCoord - 2..zCoord + 2) {
                if (!world.blockExists(x, yCoord, z)) continue
                if (world.getBlock(x, yCoord - 1, z) == Blocks.mycelium) nearbyMycelium++
                if (world.getBlock(x, yCoord, z) == Blocks.mycelium) nearbyMycelium++
            }
        }
        if (nearbyMycelium == 0) return
        val previous = witchWaterProgress
        brewTicks += nearbyMycelium
        if (brewTicks >= WITCH_WATER_TICKS) {
            setLiquid(FluidStack(witchWater, BUCKET_VOLUME))
        } else if (previous != witchWaterProgress) {
            sync()
        } else {
            markDirty()
        }
        if (world.rand.nextDouble() < 0.005) growMushroom()
    }

    private fun growMushroom() {
        val world = worldObj
        for (x in xCoord - 1..xCoord + 1) {
            for (z in zCoord - 1..zCoord + 1) {
                if (
                    world.blockExists(x, yCoord, z) &&
                        world.getBlock(x, yCoord - 1, z) == Blocks.mycelium &&
                        world.isAirBlock(x, yCoord, z)
                ) {
                    val mushroom =
                        if (world.rand.nextBoolean()) Blocks.brown_mushroom else Blocks.red_mushroom
                    world.setBlock(x, yCoord, z, mushroom)
                    return
                }
            }
        }
    }

    private fun fluidAt(block: Block): Fluid? =
        when (block) {
            Blocks.water,
            Blocks.flowing_water -> FluidRegistry.WATER
            Blocks.lava,
            Blocks.flowing_lava -> FluidRegistry.LAVA
            else -> (block as? IFluidBlock)?.fluid
        }

    private fun finishCompost() {
        compostFill = 0
        setInventorySlotContents(BARREL_OUTPUT, ItemStack(Blocks.dirt))
    }

    private fun acceptsFluid(fluid: Fluid): Boolean =
        (getBlockType() as? CompostBarrel)?.isStone == true || fluid.temperature < 301

    override fun canFill(from: ForgeDirection?, fluid: Fluid?): Boolean {
        if (
            fluid == null ||
                !acceptsFluid(fluid) ||
                product != null ||
                doll != null ||
                brewTicks > 0
        ) {
            return false
        }
        val current = liquid
        return if (current == null) compostFill == 0
        else current.getFluid() == fluid && current.amount < BUCKET_VOLUME
    }

    override fun fill(from: ForgeDirection?, resource: FluidStack?, doFill: Boolean): Int {
        if (resource == null || resource.amount <= 0 || !canFill(from, resource.getFluid()))
            return 0
        val current = liquid
        if (current != null && !current.isFluidEqual(resource)) return 0
        val present = current?.amount ?: 0
        val accepted = minOf(BUCKET_VOLUME - present, resource.amount)
        if (doFill && !worldObj.isRemote) {
            setLiquid(resource.copy().apply { amount = present + accepted })
        }
        return accepted
    }

    override fun canDrain(from: ForgeDirection?, fluid: Fluid?): Boolean =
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

    override fun drain(from: ForgeDirection?, maxDrain: Int, doDrain: Boolean): FluidStack? {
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
        sync()
    }

    private fun tickSummon(doll: SummoningDoll) {
        val world = worldObj
        if (world.difficultySetting == EnumDifficulty.PEACEFUL) return
        if (remainingSeconds > 0) {
            remainingSeconds--
            sync()
        }
        if (remainingSeconds > 0) return

        val mob = EntityList.createEntityByName(doll.entityName, world) as? EntityLiving ?: return
        mob.setLocationAndAngles(
            xCoord + 0.5,
            yCoord + 1.0,
            zCoord + 0.5,
            world.rand.nextFloat() * 360f,
            0f,
        )
        if (!world.getCollidingBoundingBoxes(mob, mob.boundingBox).isEmpty()) return
        if (!world.checkNoEntityCollision(mob.boundingBox) || world.isAnyLiquid(mob.boundingBox)) {
            return
        }
        if (!world.spawnEntityInWorld(mob)) return
        this.doll = null
        if (world.getTileEntity(xCoord, yCoord, zCoord) === this) setLiquid(null)
    }

    private fun sync() {
        markDirty()
        worldObj.markBlockForUpdate(xCoord, yCoord, zCoord)
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        if (worldObj != null) initialize()
        super.writeToNBT(tag)
        tag.setInteger("WitchWaterTicks", brewTicks)
        storedLiquid?.let { tag.setTag("Liquid", it.writeToNBT(NBTTagCompound())) }
        if (initialized) tag.setInteger("CompostFill", compostFill)
        legacyFluidName?.let { tag.setString("ExtraFluid", it) }
        legacyProduct?.let { tag.setTag("Product", it.writeToNBT(NBTTagCompound())) }
        doll?.let { tag.setTag("SummoningDoll", it.writeToNBT(NBTTagCompound())) }
        tag.setInteger("SummonSeconds", remainingSeconds)
        tag.setInteger("CompostTicks", compostTicks)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        initialized = tag.hasKey("CompostFill")
        compostFill = tag.getInteger("CompostFill").coerceIn(0, COMPOST_CAPACITY)
        val oldSoak = tag.getInteger("SoakedSeconds").coerceIn(0, 30)
        brewTicks =
            if (tag.hasKey("WitchWaterTicks"))
                tag.getInteger("WitchWaterTicks").coerceIn(0, WITCH_WATER_TICKS - 1)
            else if (initialized) {
                if (oldSoak < 30) oldSoak * WITCH_WATER_TICKS / 30 else 0
            } else oldSoak * WITCH_WATER_TICKS / 30
        legacyFluidName = tag.getString("ExtraFluid").ifEmpty { null }
        storedLiquid =
            FluidStack.loadFluidStackFromNBT(tag.getCompoundTag("Liquid"))
                ?.apply { amount = amount.coerceAtMost(BUCKET_VOLUME) }
                ?.takeIf { it.amount > 0 }
        doll =
            ItemStack.loadItemStackFromNBT(tag.getCompoundTag("SummoningDoll"))?.takeIf {
                it.item is SummoningDoll
            }
        remainingSeconds = tag.getInteger("SummonSeconds").coerceIn(0, SUMMON_SECONDS)
        legacyProduct = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Product"))
        compostTicks =
            if (tag.hasKey("CompostTicks"))
                tag.getInteger("CompostTicks").coerceIn(1, COMPOST_TICKS)
            else COMPOST_TICKS
    }

    override fun getDescriptionPacket(): S35PacketUpdateTileEntity {
        val tag = NBTTagCompound()
        writeToNBT(tag)
        return S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, tag)
    }

    override fun onDataPacket(net: NetworkManager, packet: S35PacketUpdateTileEntity) {
        readFromNBT(packet.func_148857_g())
        worldObj.markBlockRangeForRenderUpdate(xCoord, yCoord, zCoord, xCoord, yCoord, zCoord)
    }
}
