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
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.FluidTankInfo
import net.minecraftforge.fluids.IFluidBlock
import net.minecraftforge.fluids.IFluidHandler
import ooen.ProcessingInventory
import ooen.collectRainWater

internal const val WITCH_WATER_TICKS = 12_000
internal const val WITCH_WATER_SECONDS = WITCH_WATER_TICKS / 20
internal const val HOT_FLUID_TEMPERATURE = 301
private const val SUMMON_SECONDS = 30
private const val REACTION_MOB_SPAWN_ATTEMPTS = 4
private const val REACTION_MOB_SPAWN_RADIUS = 4
private const val MOB_SPAWNER_PARTICLES_EVENT = 2004
private const val WITCH_WATER_MUSHROOM_CHANCE = 0.005

internal const val BARREL_INPUT = 0
internal const val BARREL_OUTPUT = 1

internal class BarrelContents : ProcessingInventory("tile.ooen.barrel.name", 2), IFluidHandler {
    var compostFill = 0
        private set

    private var compostTicks = COMPOST_TICKS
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
            intArrayOf(BARREL_OUTPUT)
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
    ): Boolean = slot == BARREL_OUTPUT && side == ForgeDirection.DOWN.ordinal

    fun accepts(stack: ItemStack): Boolean {
        if (isOccupied || stack.stackSize <= 0) return false
        val fluid = liquid
        val summoningDoll = stack.item as? SummoningDoll
        return when {
            fluid == null -> compostFill < COMPOST_CAPACITY && PlantInputs.accepts(stack)
            summoningDoll != null -> summoningDoll.acceptsFluid(fluid.getFluid().name)
            else -> reaction(fluid, stack) != null
        }
    }

    fun process(stack: ItemStack): Boolean {
        if (!accepts(stack)) return false
        val fluid = liquid
        return when {
            fluid == null -> {
                compostFill++
                if (compostFill == COMPOST_CAPACITY) compostTicks = COMPOST_TICKS
                sync()
                true
            }
            fluid.amount < BUCKET_VOLUME -> false
            stack.item is SummoningDoll -> startSummoning(stack)
            else -> processReaction(fluid, stack)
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

    private fun processReaction(fluid: FluidStack, stack: ItemStack): Boolean {
        val reaction = reaction(fluid, stack) ?: return false
        val outputFluid = reaction.liquid
        if (outputFluid != null) {
            setLiquid(FluidStack(outputFluid, BUCKET_VOLUME))
        } else {
            val output = reaction.output(stack.itemDamage) ?: return false
            finishReaction(output)
            reaction.spawn?.let(::spawnReactionMobs)
        }
        return true
    }

    private fun reaction(
        fluid: FluidStack,
        stack: ItemStack,
    ): BarrelReactions.Reaction? =
        BarrelReactions.entries.firstOrNull { it.fluid == fluid.getFluid() && it.matches(stack) }

    private fun finishReaction(output: ItemStack) {
        storedLiquid = null
        brewTicks = 0
        setInventorySlotContents(BARREL_OUTPUT, output.copy())
    }

    private fun spawnReactionMobs(name: String) {
        val world = worldObj
        if (world.difficultySetting == EnumDifficulty.PEACEFUL) return
        repeat(REACTION_MOB_SPAWN_ATTEMPTS) {
            val mob = EntityList.createEntityByName(name, world) as? EntityLiving ?: return
            if (mob is EntitySlime) {
                val tag = NBTTagCompound().also(mob::writeEntityToNBT)
                tag.setInteger("Size", 0)
                mob.readEntityFromNBT(tag)
                mob.health = mob.maxHealth
            }

            fun offset(
                base: Int,
                center: Double,
            ): Int =
                MathHelper.floor_double(
                    base +
                        (world.rand.nextDouble() - world.rand.nextDouble()) *
                            REACTION_MOB_SPAWN_RADIUS +
                        center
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
                world.playAuxSFX(MOB_SPAWNER_PARTICLES_EVENT, xCoord, yCoord, zCoord, 0)
                mob.spawnExplosionParticle()
            }
        }
    }

    override fun updateEntity() {
        if (worldObj.isRemote) return
        if (compostFill == COMPOST_CAPACITY) {
            if (--compostTicks <= 0) finishCompost() else markDirty()
        }
        getStackInSlot(BARREL_INPUT)?.let { if (process(it)) decrStackSize(BARREL_INPUT, 1) }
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
        val current = storedLiquid?.takeIf { it.amount >= BUCKET_VOLUME } ?: return
        val fluid = current.getFluid()
        if (brewTicks == 0) {
            val above = fluidAt(worldObj.getBlock(xCoord, yCoord + 1, zCoord))
            val output =
                when {
                    fluid == FluidRegistry.WATER && above == FluidRegistry.LAVA -> {
                        Blocks.cobblestone
                    }

                    fluid == FluidRegistry.LAVA && above == FluidRegistry.WATER -> {
                        Blocks.obsidian
                    }

                    else -> {
                        null
                    }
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
        if (nearbyMycelium == 0) {
            if (brewTicks > 0) {
                brewTicks = 0
                sync()
            }
            return
        }
        val previous = witchWaterProgress
        brewTicks += nearbyMycelium
        if (brewTicks >= WITCH_WATER_TICKS) {
            setLiquid(FluidStack(witchWater, BUCKET_VOLUME))
        } else if (previous != witchWaterProgress) {
            sync()
        } else {
            markDirty()
        }
        if (world.rand.nextDouble() < WITCH_WATER_MUSHROOM_CHANCE) growMushroom()
    }

    private fun growMushroom() {
        val world = worldObj
        for (x in xCoord - 1..xCoord + 1) {
            for (z in zCoord - 1..zCoord + 1) {
                val canGrow =
                    world.blockExists(x, yCoord, z) &&
                        world.getBlock(x, yCoord - 1, z) == Blocks.mycelium &&
                        world.isAirBlock(x, yCoord, z)
                if (!canGrow) continue
                val mushroom =
                    if (world.rand.nextBoolean()) Blocks.brown_mushroom else Blocks.red_mushroom
                world.setBlock(x, yCoord, z, mushroom)
                return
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
        (getBlockType() as? CompostBarrel)?.acceptsHotFluids == true ||
            fluid.temperature < HOT_FLUID_TEMPERATURE

    override fun canFill(
        from: ForgeDirection?,
        fluid: Fluid?,
    ): Boolean {
        if (fluid == null || !acceptsFluid(fluid) || isOccupied) return false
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
        sync()
    }

    private fun tickSummon(doll: SummoningDoll) {
        val world = worldObj
        if (world.difficultySetting == EnumDifficulty.PEACEFUL) return
        if (remainingSeconds > 0) {
            remainingSeconds--
            sync()
        }
        if (remainingSeconds <= 0) trySpawnSummonedMob(world, doll)
    }

    private fun trySpawnSummonedMob(world: World, doll: SummoningDoll) {
        val mob = EntityList.createEntityByName(doll.entityName, world) as? EntityLiving ?: return
        mob.setLocationAndAngles(
            xCoord + 0.5,
            yCoord + 1.0,
            zCoord + 0.5,
            world.rand.nextFloat() * 360f,
            0f,
        )
        val collisionFree =
            world.getCollidingBoundingBoxes(mob, mob.boundingBox).isEmpty() &&
                world.checkNoEntityCollision(mob.boundingBox)
        val canSpawn = collisionFree && !world.isAnyLiquid(mob.boundingBox)
        if (canSpawn && world.spawnEntityInWorld(mob)) {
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
        tag.setInteger("CompostFill", compostFill)
        doll?.let { tag.setTag("SummoningDoll", it.writeToNBT(NBTTagCompound())) }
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
        val brewingWater = storedLiquid?.takeIf { it.amount == BUCKET_VOLUME }?.getFluid()
        brewTicks =
            if (brewingWater == FluidRegistry.WATER) {
                tag.getInteger("WitchWaterTicks").coerceIn(0, WITCH_WATER_TICKS - 1)
            } else 0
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
