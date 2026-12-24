package ooen.industria

import cofh.api.energy.IEnergyReceiver
import com.cleanroommc.modularui.api.IGuiHolder
import com.cleanroommc.modularui.factory.PosGuiData
import com.cleanroommc.modularui.screen.ModularPanel
import com.cleanroommc.modularui.screen.ModularScreen
import com.cleanroommc.modularui.screen.UISettings
import com.cleanroommc.modularui.utils.item.ItemStackHandler
import com.cleanroommc.modularui.value.sync.PanelSyncManager
import com.gtnewhorizon.gtnhlib.util.ItemUtil
import cpw.mods.fml.common.Optional
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.util.Random
import kotlin.collections.ArrayDeque
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.inventory.ISidedInventory
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.nbt.NBTTagList
import net.minecraft.tileentity.TileEntity
import net.minecraftforge.common.util.Constants.NBT
import net.minecraftforge.common.util.ForgeDirection

internal const val INPUT_SLOT = 0
internal const val TOOL_SLOT = 1
private const val OUTPUT_SLOT_COUNT = 9
internal val OUTPUT_SLOTS = (TOOL_SLOT + 1)..(TOOL_SLOT + OUTPUT_SLOT_COUNT)
internal val ENERGY_CAPACITY: Int
    get() = IndustriaConfig.machines.energyCapacity
internal val ENERGY_PER_TICK: Int
    get() = IndustriaConfig.machines.baseEnergyPerTick
private const val ENERGY_TRANSFER_PER_TICK = 200
private const val ENERGY_RECEIVE_DIVISOR = 10
private val SPEED_UPGRADE_ENERGY_PER_TICK: Int
    get() = IndustriaConfig.machines.speedUpgradeExtraRf
private val FORTUNE_UPGRADE_ENERGY_PER_TICK: Int
    get() = IndustriaConfig.machines.fortuneUpgradeExtraRf
internal val WORK_PER_BATCH: Int
    get() = IndustriaConfig.machines.workPerBatch

internal enum class MachineStatus(val langKey: String) {
    IDLE("ooen.machine.status.idle"),
    RUNNING("ooen.machine.status.running"),
    OUTPUT_BLOCKED("ooen.machine.output_blocked"),
    NO_POWER("ooen.machine.status.no_power"),
    NO_TOOL("ooen.machine.status.no_tool"),
    REDSTONE_PAUSED("ooen.machine.status.redstone_paused"),
}

@Optional.Interface(modid = "CoFHCore", iface = "cofh.api.energy.IEnergyReceiver")
internal abstract class AutoMachineTile<Recipe : Any>(internal val spec: MachineSpec) :
    TileEntity(), IEnergyReceiver, ISidedInventory, IGuiHolder<PosGuiData> {
    internal val id: String
        get() = spec.id

    internal val upgrades: List<SieveUpgrade>
        get() = spec.upgrades

    internal val usesTool: Boolean
        get() = spec.usesTool

    internal val hasRedstoneControl: Boolean
        get() = spec.hasRedstoneControl

    private class Batch(
        input: ItemStack,
        tool: ItemStack?,
        val speed: Int,
        val fortune: Int,
        var work: Int = 0,
    ) {
        val input = input.copy().apply { stackSize = 1 }
        val tool = tool?.copy()?.apply { stackSize = 1 }

        fun matches(
            input: ItemStack?,
            tool: ItemStack?,
            speed: Int,
            fortune: Int,
        ): Boolean {
            val sameStacks =
                (this.input === input || ItemUtil.areStacksEqual(this.input, input)) &&
                    (this.tool === tool || ItemUtil.areStacksEqual(this.tool, tool))
            return sameStacks && this.speed == speed && this.fortune == fortune
        }
    }

    protected val energy = MachineCharge(spec.power.capacity)
    private val pending = ArrayDeque<ItemStack>()
    private var batch: Batch? = null

    internal var redstoneMode = RedstoneMode.IGNORE
        set(value) {
            if (field == value) return
            field = value
            if (worldObj != null && !worldObj.isRemote) markDirty()
        }

    protected abstract fun acceptsInput(stack: ItemStack): Boolean

    protected open fun acceptsTool(stack: ItemStack): Boolean = false

    protected abstract fun findRecipe(
        input: ItemStack,
        tool: ItemStack?,
    ): Recipe?

    protected abstract fun roll(
        recipe: Recipe,
        random: Random,
        tool: ItemStack?,
    ): List<ItemStack>

    protected open fun inputCount(recipe: Recipe): Int = 1

    internal fun upgradeSlot(index: Int): Int = OUTPUT_SLOTS.last + 1 + index

    protected fun upgradeLevel(upgrade: SieveUpgrade): Int {
        val index = upgrades.indexOf(upgrade)
        if (index < 0) return 0
        return slots
            .getStackInSlot(upgradeSlot(index))
            ?.takeIf { it.item == upgrade.item }
            ?.stackSize
            ?.coerceIn(0, upgrade.limit) ?: 0
    }

    private val inventory =
        object : ItemStackHandler(upgradeSlot(upgrades.size)) {
            override fun getSlotLimit(slot: Int): Int =
                when {
                    slot !in 0..<slots -> 0
                    slot == TOOL_SLOT -> 1
                    slot >= upgradeSlot(0) -> upgrades.getOrNull(slot - upgradeSlot(0))?.limit ?: 0
                    else -> 64
                }

            override fun isItemValid(
                slot: Int,
                stack: ItemStack?,
            ): Boolean {
                if (stack == null || stack.stackSize <= 0) return false
                return when (slot) {
                    INPUT_SLOT -> acceptsInput(stack)
                    TOOL_SLOT -> usesTool && acceptsTool(stack)
                    else -> upgrades.getOrNull(slot - upgradeSlot(0))?.item == stack.item
                }
            }

            override fun insertItem(
                slot: Int,
                stack: ItemStack?,
                simulate: Boolean,
            ): ItemStack? =
                if (isItemValid(slot, stack)) super.insertItem(slot, stack, simulate) else stack

            fun insertOutput(stack: ItemStack): ItemStack? {
                var remainder: ItemStack? = stack
                // Fill existing stacks before opening a new slot.
                for (empty in listOf(false, true)) {
                    for (slot in OUTPUT_SLOTS) {
                        if ((getStackInSlot(slot) == null) != empty) continue
                        remainder = super.insertItem(slot, remainder ?: return null, false)
                    }
                }
                return remainder
            }

            override fun onContentsChanged(slot: Int) {
                if (worldObj?.isRemote != true) markDirty()
            }
        }

    internal val slots: ItemStackHandler
        get() = inventory

    internal val progress: Double
        get() = (batch?.work ?: 0).toDouble() / WORK_PER_BATCH

    internal val outputBlocked: Boolean
        get() = pending.isNotEmpty()

    internal val status: MachineStatus
        get() {
            if (outputBlocked) return MachineStatus.OUTPUT_BLOCKED
            if (!redstoneEnabled) return MachineStatus.REDSTONE_PAUSED
            val input = slots.getStackInSlot(INPUT_SLOT)?.takeIf { it.stackSize > 0 }
            val tool =
                if (usesTool) slots.getStackInSlot(TOOL_SLOT)?.takeIf { it.stackSize > 0 } else null
            return when {
                usesTool && tool == null -> MachineStatus.NO_TOOL
                input == null -> MachineStatus.IDLE
                energy.stored < energyCostPerTick -> MachineStatus.NO_POWER
                findRecipe(input, tool) == null -> MachineStatus.IDLE
                batch != null || input.stackSize >= spec.retainedInput + 1 -> MachineStatus.RUNNING
                else -> MachineStatus.IDLE
            }
        }

    private val redstoneEnabled: Boolean
        get() {
            val mode =
                when (val policy = spec.redstone) {
                    RedstonePolicy.Configurable -> redstoneMode
                    is RedstonePolicy.Fixed -> policy.mode
                }
            val world = worldObj ?: return mode == RedstoneMode.IGNORE
            return mode == RedstoneMode.IGNORE ||
                world.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord) ==
                    (mode == RedstoneMode.HIGH)
        }

    private val energyCostPerTick: Int
        get() =
            spec.power.basePerTick +
                SPEED_UPGRADE_ENERGY_PER_TICK * upgradeLevel(SieveUpgrade.SPEED) +
                FORTUNE_UPGRADE_ENERGY_PER_TICK * upgradeLevel(SieveUpgrade.FORTUNE)

    override fun updateEntity() {
        if (worldObj.isRemote) return
        if (outputBlocked) flushOutput()
        if (outputBlocked) return
        if (redstoneEnabled) workOnBatch()
    }

    private fun workOnBatch() {
        val input = slots.getStackInSlot(INPUT_SLOT)?.takeIf { it.stackSize > 0 }
        val tool =
            if (usesTool) slots.getStackInSlot(TOOL_SLOT)?.takeIf { it.stackSize > 0 } else null
        val speed = upgradeLevel(SieveUpgrade.SPEED)
        val fortune = upgradeLevel(SieveUpgrade.FORTUNE)
        val energyCost =
            spec.power.basePerTick +
                SPEED_UPGRADE_ENERGY_PER_TICK * speed +
                FORTUNE_UPGRADE_ENERGY_PER_TICK * fortune
        if (batch?.matches(input, tool, speed, fortune) == false) {
            batch = null
            markDirty()
        }
        val hasTool = !usesTool || tool != null
        if (input == null || !hasTool || energy.stored < energyCost) return
        val recipe = findRecipe(input, tool) ?: return
        val count = inputCount(recipe)
        if (input.stackSize >= count + spec.retainedInput) {
            val active = batch ?: Batch(input, tool, speed, fortune).also { batch = it }
            energy.stored -= energyCost
            active.work += spec.toolMode.workPerTick(tool) * (1 + speed)
            if (active.work >= WORK_PER_BATCH) {
                val drops = roll(recipe, worldObj.rand, tool)
                slots.extractItem(INPUT_SLOT, count, false)
                pending.addAll(drops)
                batch = null
                flushOutput()
            }
            markDirty()
        }
    }

    private fun flushOutput() {
        // Try each reserved drop once so a blocked stack cannot hold up other outputs.
        repeat(pending.size) {
            inventory.insertOutput(pending.removeFirst())?.let(pending::addLast)
        }
    }

    internal fun removeContents(): List<ItemStack> = buildList {
        for (slot in 0..<sizeInventory) getStackInSlotOnClosing(slot)?.let(::add)
        addAll(pending)
        pending.clear()
    }

    override fun buildUI(
        guiData: PosGuiData,
        syncManager: PanelSyncManager,
        settings: UISettings,
    ): ModularPanel {
        settings.canInteractWith(::isUseableByPlayer)
        return autoMachinePanel(this, syncManager)
    }

    @SideOnly(Side.CLIENT)
    override fun createScreen(
        data: PosGuiData,
        mainPanel: ModularPanel,
    ): ModularScreen = ModularScreen("ooen_industria", mainPanel)

    override fun canConnectEnergy(from: ForgeDirection?): Boolean =
        spec.power.kind.acceptsRf && from != null && from != ForgeDirection.UNKNOWN

    override fun receiveEnergy(
        from: ForgeDirection?,
        amount: Int,
        simulate: Boolean,
    ): Int {
        if (!canConnectEnergy(from) || amount <= 0 || worldObj?.isRemote == true) return 0
        val maxReceive = maxOf(ENERGY_TRANSFER_PER_TICK, energy.capacity / ENERGY_RECEIVE_DIVISOR)
        val received = minOf(amount, maxReceive, energy.capacity - energy.stored)
        if (!simulate) energy.stored += received
        if (received > 0 && !simulate) markDirty()
        return received
    }

    override fun getEnergyStored(from: ForgeDirection?): Int = energy.stored

    override fun getMaxEnergyStored(from: ForgeDirection?): Int = energy.capacity

    override fun getSizeInventory(): Int = slots.slots

    override fun getStackInSlot(slot: Int): ItemStack? =
        if (slot in 0..<sizeInventory) slots.getStackInSlot(slot) else null

    override fun decrStackSize(
        slot: Int,
        count: Int,
    ): ItemStack? =
        if (slot in 0..<sizeInventory && count > 0) slots.extractItem(slot, count, false) else null

    override fun getStackInSlotOnClosing(slot: Int): ItemStack? =
        if (slot in 0..<sizeInventory) {
            slots.getStackInSlot(slot)?.also { slots.setStackInSlot(slot, null) }
        } else {
            null
        }

    override fun setInventorySlotContents(
        slot: Int,
        stack: ItemStack?,
    ) {
        if (slot !in 0..<sizeInventory) return
        val normalized =
            stack
                ?.takeIf { it.stackSize > 0 }
                ?.let {
                    val limit = minOf(it.maxStackSize, slots.getSlotLimit(slot))
                    if (limit <= 0) {
                        null
                    } else if (it.stackSize > limit) {
                        it.copy().apply { stackSize = limit }
                    } else {
                        it
                    }
                }
        slots.setStackInSlot(slot, normalized)
    }

    override fun getInventoryName(): String = "tile.ooen.$id.name"

    override fun hasCustomInventoryName(): Boolean = false

    override fun getInventoryStackLimit(): Int = 64

    override fun isUseableByPlayer(player: EntityPlayer): Boolean =
        player.worldObj === worldObj &&
            !isInvalid &&
            worldObj.getTileEntity(xCoord, yCoord, zCoord) === this &&
            player.getDistanceSq(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5) <= 64.0

    override fun openInventory() {}

    override fun closeInventory() {}

    override fun isItemValidForSlot(
        slot: Int,
        stack: ItemStack,
    ): Boolean = slots.isItemValid(slot, stack)

    override fun getAccessibleSlotsFromSide(side: Int): IntArray =
        when (ForgeDirection.getOrientation(side)) {
            ForgeDirection.DOWN -> OUTPUT_SLOTS.toList().toIntArray()
            ForgeDirection.UP -> intArrayOf(INPUT_SLOT)
            ForgeDirection.UNKNOWN -> intArrayOf()
            else -> if (usesTool) intArrayOf(INPUT_SLOT, TOOL_SLOT) else intArrayOf(INPUT_SLOT)
        }

    override fun canInsertItem(
        slot: Int,
        stack: ItemStack,
        side: Int,
    ): Boolean =
        slot in getAccessibleSlotsFromSide(side) &&
            isItemValidForSlot(slot, stack) &&
            (slot != TOOL_SLOT || (stack.stackSize == 1 && getStackInSlot(slot) == null))

    override fun canExtractItem(
        slot: Int,
        stack: ItemStack,
        side: Int,
    ): Boolean =
        slot in getAccessibleSlotsFromSide(side) && (slot in OUTPUT_SLOTS || slot == TOOL_SLOT)

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setInteger("Energy", energy.stored)
        if (hasRedstoneControl) tag.setInteger("RedstoneMode", redstoneMode.ordinal)
        tag.setTag("Inventory", slots.serializeNBT())
        val active = batch
        tag.setInteger("Work", active?.work ?: 0)
        tag.setInteger("Speed", active?.speed ?: 0)
        tag.setInteger("Fortune", active?.fortune ?: 0)
        tag.removeTag("ProcessingInput")
        tag.removeTag("ProcessingTool")
        if (active != null) {
            tag.setTag("ProcessingInput", active.input.writeToNBT(NBTTagCompound()))
            active.tool?.let { tag.setTag("ProcessingTool", it.writeToNBT(NBTTagCompound())) }
        }
        val outputs = NBTTagList()
        for (stack in pending) {
            val output = stack.writeToNBT(NBTTagCompound())
            output.setInteger("Count", stack.stackSize)
            outputs.appendTag(output)
        }
        tag.setTag("Pending", outputs)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        energy.stored = tag.getInteger("Energy")
        if (hasRedstoneControl) {
            redstoneMode =
                RedstoneMode.entries.getOrNull(tag.getInteger("RedstoneMode"))
                    ?: RedstoneMode.IGNORE
        }
        val savedInventory =
            tag.getCompoundTag("Inventory").copy() as? NBTTagCompound ?: NBTTagCompound()
        savedInventory.setInteger("Size", inventory.slots)
        slots.deserializeNBT(savedInventory)
        val work = tag.getInteger("Work").coerceIn(0, WORK_PER_BATCH - 1)
        val input = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("ProcessingInput"))
        val tool = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("ProcessingTool"))
        val hasTool = !usesTool || tool != null
        batch =
            if (work > 0 && input != null && hasTool) {
                Batch(
                    input,
                    tool.takeIf { usesTool },
                    tag.getInteger("Speed"),
                    tag.getInteger("Fortune"),
                    work,
                )
            } else {
                null
            }
        val outputs = tag.getTagList("Pending", NBT.TAG_COMPOUND)
        pending.clear()
        for (index in 0..<outputs.tagCount()) {
            val output = outputs.getCompoundTagAt(index)
            val count = output.getInteger("Count")
            if (count <= 0) continue
            ItemStack.loadItemStackFromNBT(output)?.let {
                it.stackSize = count
                pending.addLast(it)
            }
        }
    }
}
