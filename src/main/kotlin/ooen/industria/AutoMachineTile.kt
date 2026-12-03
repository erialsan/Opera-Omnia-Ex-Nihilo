package ooen.industria

import cofh.api.energy.EnergyStorage
import cofh.api.energy.IEnergyReceiver
import com.cleanroommc.modularui.api.IGuiHolder
import com.cleanroommc.modularui.factory.PosGuiData
import com.cleanroommc.modularui.screen.ModularPanel
import com.cleanroommc.modularui.screen.ModularScreen
import com.cleanroommc.modularui.screen.UISettings
import com.cleanroommc.modularui.utils.item.ItemStackHandler
import com.cleanroommc.modularui.value.sync.PanelSyncManager
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.util.Random
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.inventory.ISidedInventory
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.nbt.NBTTagList
import net.minecraft.tileentity.TileEntity
import net.minecraftforge.common.util.Constants.NBT
import net.minecraftforge.common.util.ForgeDirection
import ooen.processingWork

internal const val INPUT_SLOT = 0
internal const val TOOL_SLOT = 1
private const val OUTPUT_SLOT_COUNT = 9
internal val OUTPUT_SLOTS = (TOOL_SLOT + 1)..(TOOL_SLOT + OUTPUT_SLOT_COUNT)
internal const val ENERGY_CAPACITY = 10_000
internal const val ENERGY_PER_TICK = 20
private const val ENERGY_TRANSFER_PER_TICK = 200
private const val SPEED_UPGRADE_ENERGY_PER_TICK = 10
private const val FORTUNE_UPGRADE_ENERGY_PER_TICK = 20
private const val WORK_PER_BATCH = 400

internal abstract class AutoMachineTile<Recipe : Any>(
    internal val id: String,
    internal val upgrades: List<SieveUpgrade> = emptyList(),
) : TileEntity(), IEnergyReceiver, ISidedInventory, IGuiHolder<PosGuiData> {
    private class Batch(
        val input: ItemStack,
        val tool: ItemStack,
        val speed: Int,
        val fortune: Int,
        var work: Int = 0,
    )

    private val energy =
        EnergyStorage(ENERGY_CAPACITY, ENERGY_TRANSFER_PER_TICK, ENERGY_TRANSFER_PER_TICK)
    private val pending = ArrayDeque<ItemStack>()
    private var batch: Batch? = null

    protected abstract fun acceptsInput(stack: ItemStack): Boolean

    protected abstract fun acceptsTool(stack: ItemStack): Boolean

    protected abstract fun findRecipe(
        input: ItemStack,
        tool: ItemStack,
    ): Recipe?

    protected abstract fun roll(
        recipe: Recipe,
        random: Random,
        tool: ItemStack,
    ): List<ItemStack>

    internal fun upgradeSlot(index: Int): Int = OUTPUT_SLOTS.last + 1 + index

    protected fun upgradeLevel(upgrade: SieveUpgrade): Int {
        val index = upgrades.indexOf(upgrade)
        if (index < 0) return 0
        val stack = slots.getStackInSlot(upgradeSlot(index)) ?: return 0
        return if (stack.item == upgrade.item) {
            stack.stackSize.coerceIn(0, MAX_SIEVE_UPGRADES)
        } else {
            0
        }
    }

    private val inventory =
        object : ItemStackHandler(upgradeSlot(upgrades.size)) {
            override fun getSlotLimit(slot: Int): Int =
                when {
                    slot == TOOL_SLOT -> 1
                    slot >= upgradeSlot(0) -> MAX_SIEVE_UPGRADES
                    else -> 64
                }

            override fun isItemValid(
                slot: Int,
                stack: ItemStack?,
            ): Boolean {
                if (stack == null || stack.stackSize <= 0) return false
                return when (slot) {
                    INPUT_SLOT -> acceptsInput(stack)
                    TOOL_SLOT -> acceptsTool(stack)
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

    override fun updateEntity() {
        if (worldObj.isRemote) return
        if (outputBlocked) flushOutput()
        if (!outputBlocked) workOnBatch()
    }

    private fun workOnBatch() {
        val input = slots.getStackInSlot(INPUT_SLOT)?.takeIf { it.stackSize > 0 }
        val tool = slots.getStackInSlot(TOOL_SLOT)?.takeIf { it.stackSize > 0 }
        val speed = upgradeLevel(SieveUpgrade.SPEED)
        val fortune = upgradeLevel(SieveUpgrade.FORTUNE)
        val energyCost =
            ENERGY_PER_TICK +
                SPEED_UPGRADE_ENERGY_PER_TICK * speed +
                FORTUNE_UPGRADE_ENERGY_PER_TICK * fortune
        resetIfBatchChanged(input, tool, speed, fortune)
        if (input == null || tool == null || energy.energyStored < energyCost) return
        val recipe = findRecipe(input, tool) ?: return

        val active =
            batch
                ?: Batch(
                        input.copy().apply { stackSize = 1 },
                        tool.copy().apply { stackSize = 1 },
                        speed,
                        fortune,
                    )
                    .also { batch = it }
        energy.extractEnergy(energyCost, false)
        active.work += processingWork(tool) * (1 + speed)
        if (active.work >= WORK_PER_BATCH) {
            val drops = roll(recipe, worldObj.rand, tool)
            slots.extractItem(INPUT_SLOT, 1, false)
            pending.addAll(drops)
            batch = null
            flushOutput()
        }
        markDirty()
    }

    private fun resetIfBatchChanged(input: ItemStack?, tool: ItemStack?, speed: Int, fortune: Int) {
        val previous = batch ?: return
        val sameStacks = matches(previous.input, input) && matches(previous.tool, tool)
        if (!sameStacks || previous.speed != speed || previous.fortune != fortune) {
            batch = null
            markDirty()
        }
    }

    private fun matches(
        previous: ItemStack,
        current: ItemStack?,
    ): Boolean =
        current != null &&
            previous.isItemEqual(current) &&
            ItemStack.areItemStackTagsEqual(previous, current)

    private fun flushOutput() {
        // Try each reserved drop once so a blocked stack cannot hold up other outputs.
        repeat(pending.size) {
            inventory.insertOutput(pending.removeFirst())?.let(pending::addLast)
        }
    }

    internal fun removeContents(): List<ItemStack> = buildList {
        for (slot in 0 until sizeInventory) getStackInSlotOnClosing(slot)?.let(::add)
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
        from != null && from != ForgeDirection.UNKNOWN

    override fun receiveEnergy(
        from: ForgeDirection?,
        amount: Int,
        simulate: Boolean,
    ): Int {
        if (!canConnectEnergy(from) || amount <= 0 || worldObj?.isRemote == true) return 0
        val received = energy.receiveEnergy(amount, simulate)
        if (received > 0 && !simulate) markDirty()
        return received
    }

    override fun getEnergyStored(from: ForgeDirection?): Int = energy.energyStored

    override fun getMaxEnergyStored(from: ForgeDirection?): Int = energy.maxEnergyStored

    override fun getSizeInventory(): Int = slots.slots

    override fun getStackInSlot(slot: Int): ItemStack? = slots.getStackInSlot(slot)

    override fun decrStackSize(
        slot: Int,
        count: Int,
    ): ItemStack? = if (count > 0) slots.extractItem(slot, count, false) else null

    override fun getStackInSlotOnClosing(slot: Int): ItemStack? =
        slots.getStackInSlot(slot)?.also { slots.setStackInSlot(slot, null) }

    override fun setInventorySlotContents(
        slot: Int,
        stack: ItemStack?,
    ) {
        slots.setStackInSlot(slot, stack)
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
            else -> intArrayOf(INPUT_SLOT, TOOL_SLOT)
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
        energy.writeToNBT(tag)
        tag.setTag("Inventory", slots.serializeNBT())
        val active = batch
        tag.setInteger("Work", active?.work ?: 0)
        tag.setInteger("Speed", active?.speed ?: 0)
        tag.setInteger("Fortune", active?.fortune ?: 0)
        tag.removeTag("ProcessingInput")
        tag.removeTag("ProcessingTool")
        if (active != null) {
            tag.setTag("ProcessingInput", active.input.writeToNBT(NBTTagCompound()))
            tag.setTag("ProcessingTool", active.tool.writeToNBT(NBTTagCompound()))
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
        energy.readFromNBT(tag)
        val savedInventory = tag.getCompoundTag("Inventory").copy() as NBTTagCompound
        savedInventory.setInteger("Size", inventory.slots)
        slots.deserializeNBT(savedInventory)
        val work = tag.getInteger("Work").coerceIn(0, WORK_PER_BATCH - 1)
        val input = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("ProcessingInput"))
        val tool =
            ItemStack.loadItemStackFromNBT(tag.getCompoundTag("ProcessingTool"))
                ?: ItemStack.loadItemStackFromNBT(tag.getCompoundTag("ProcessingMesh"))
        batch =
            if (work > 0 && input != null && tool != null) {
                Batch(input, tool, tag.getInteger("Speed"), tag.getInteger("Fortune"), work)
            } else {
                null
            }
        val outputs = tag.getTagList("Pending", NBT.TAG_COMPOUND)
        pending.clear()
        for (index in 0 until outputs.tagCount()) {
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
