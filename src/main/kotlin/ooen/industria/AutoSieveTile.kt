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
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.inventory.ISidedInventory
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.nbt.NBTTagList
import net.minecraft.tileentity.TileEntity
import net.minecraftforge.common.util.Constants.NBT
import net.minecraftforge.common.util.ForgeDirection
import ooen.cribrum.MeshTier
import ooen.cribrum.SieveRecipes
import ooen.cribrum.StringMesh
import ooen.cribrum.sieveWorkPerStroke

internal const val INPUT_SLOT = 0
internal const val MESH_SLOT = 1
internal val OUTPUT_SLOTS = 2..10
internal const val ENERGY_CAPACITY = 10_000
internal const val ENERGY_PER_TICK = 20
private const val WORK_PER_BATCH = 400

internal class AutoSieveTile :
    TileEntity(), IEnergyReceiver, ISidedInventory, IGuiHolder<PosGuiData> {
    private val energy = EnergyStorage(ENERGY_CAPACITY, 200, ENERGY_PER_TICK)
    private val pending = ArrayDeque<ItemStack>()
    private var work = 0
    private var processingInput: ItemStack? = null
    private var processingMesh: ItemStack? = null

    internal val slots: ItemStackHandler =
        object : ItemStackHandler(OUTPUT_SLOTS.last + 1) {
            override fun getSlotLimit(slot: Int): Int = if (slot == MESH_SLOT) 1 else 64

            override fun isItemValid(slot: Int, stack: ItemStack?): Boolean {
                if (stack == null) return false
                return when (slot) {
                    INPUT_SLOT ->
                        MeshTier.entries.any {
                            it.isAvailable() && SieveRecipes.inputFor(stack, it, false) != null
                        }
                    MESH_SLOT -> meshTier(stack) != null
                    else -> false
                }
            }

            override fun onContentsChanged(slot: Int) {
                if (worldObj?.isRemote != true) markDirty()
            }
        }

    internal val progress: Double
        get() = work.toDouble() / WORK_PER_BATCH

    override fun updateEntity() {
        if (worldObj.isRemote) return
        if (pending.isNotEmpty()) {
            flushOutput()
            if (pending.isNotEmpty()) return
        }
        val input = slots.getStackInSlot(INPUT_SLOT)
        val mesh = slots.getStackInSlot(MESH_SLOT)
        if (work > 0 && (!matches(processingInput, input) || !matches(processingMesh, mesh))) {
            work = 0
            markDirty()
        }
        if (input == null || mesh == null) return
        val tier = meshTier(mesh) ?: return
        val recipe = SieveRecipes.inputFor(input, tier, false) ?: return
        if (energy.energyStored < ENERGY_PER_TICK) return

        if (work == 0) {
            processingInput = input.copy()
            processingMesh = mesh.copy()
        }
        energy.extractEnergy(ENERGY_PER_TICK, false)
        work += sieveWorkPerStroke(mesh)
        if (work >= WORK_PER_BATCH) {
            val fortune = EnchantmentHelper.getEnchantmentLevel(Enchantment.fortune.effectId, mesh)
            slots.extractItem(INPUT_SLOT, 1, false)
            pending.addAll(SieveRecipes.roll(recipe, tier, worldObj.rand, fortune))
            work = 0
            flushOutput()
        }
        markDirty()
    }

    private fun matches(previous: ItemStack?, current: ItemStack?): Boolean =
        previous != null &&
            current != null &&
            previous.isItemEqual(current) &&
            ItemStack.areItemStackTagsEqual(previous, current)

    private fun flushOutput() {
        while (pending.isNotEmpty()) {
            var remainder: ItemStack? = pending.removeFirst()
            for (slot in OUTPUT_SLOTS) {
                remainder = slots.insertItem(slot, remainder ?: break, false)
            }
            if (remainder != null) {
                pending.addFirst(remainder)
                return
            }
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
        return autoSievePanel(this, syncManager)
    }

    @SideOnly(Side.CLIENT)
    override fun createScreen(data: PosGuiData, mainPanel: ModularPanel): ModularScreen =
        ModularScreen("ooen_industria", mainPanel)

    override fun canConnectEnergy(from: ForgeDirection?): Boolean =
        from != null && from != ForgeDirection.UNKNOWN

    override fun receiveEnergy(from: ForgeDirection?, amount: Int, simulate: Boolean): Int {
        if (!canConnectEnergy(from) || amount <= 0 || worldObj?.isRemote == true) return 0
        val received = energy.receiveEnergy(amount, simulate)
        if (received > 0 && !simulate) markDirty()
        return received
    }

    override fun getEnergyStored(from: ForgeDirection?): Int = energy.energyStored

    override fun getMaxEnergyStored(from: ForgeDirection?): Int = energy.maxEnergyStored

    override fun getSizeInventory(): Int = slots.slots

    override fun getStackInSlot(slot: Int): ItemStack? = slots.getStackInSlot(slot)

    override fun decrStackSize(slot: Int, count: Int): ItemStack? =
        slots.extractItem(slot, count, false)

    override fun getStackInSlotOnClosing(slot: Int): ItemStack? =
        slots.getStackInSlot(slot)?.also { slots.setStackInSlot(slot, null) }

    override fun setInventorySlotContents(slot: Int, stack: ItemStack?) {
        slots.setStackInSlot(slot, stack)
    }

    override fun getInventoryName(): String = "tile.ooen.auto_sieve.name"

    override fun hasCustomInventoryName(): Boolean = false

    override fun getInventoryStackLimit(): Int = 64

    override fun isUseableByPlayer(player: EntityPlayer): Boolean =
        player.worldObj === worldObj &&
            !isInvalid &&
            worldObj.getTileEntity(xCoord, yCoord, zCoord) === this &&
            player.getDistanceSq(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5) <= 64.0

    override fun openInventory() {}

    override fun closeInventory() {}

    override fun isItemValidForSlot(slot: Int, stack: ItemStack): Boolean =
        slots.isItemValid(slot, stack)

    override fun getAccessibleSlotsFromSide(side: Int): IntArray =
        if (side == ForgeDirection.DOWN.ordinal) OUTPUT_SLOTS.toList().toIntArray()
        else intArrayOf(INPUT_SLOT)

    override fun canInsertItem(slot: Int, stack: ItemStack, side: Int): Boolean =
        side != ForgeDirection.DOWN.ordinal && slot == INPUT_SLOT && isItemValidForSlot(slot, stack)

    override fun canExtractItem(slot: Int, stack: ItemStack, side: Int): Boolean =
        side == ForgeDirection.DOWN.ordinal && slot in OUTPUT_SLOTS

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        energy.writeToNBT(tag)
        tag.setTag("Inventory", slots.serializeNBT())
        tag.setInteger("Work", work)
        if (work > 0) {
            processingInput?.let { tag.setTag("ProcessingInput", it.writeToNBT(NBTTagCompound())) }
            processingMesh?.let { tag.setTag("ProcessingMesh", it.writeToNBT(NBTTagCompound())) }
        }
        val outputs = NBTTagList()
        for (stack in pending) outputs.appendTag(stack.writeToNBT(NBTTagCompound()))
        tag.setTag("Pending", outputs)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        energy.readFromNBT(tag)
        slots.deserializeNBT(tag.getCompoundTag("Inventory"))
        work = tag.getInteger("Work").coerceIn(0, WORK_PER_BATCH - 1)
        processingInput = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("ProcessingInput"))
        processingMesh = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("ProcessingMesh"))
        val outputs = tag.getTagList("Pending", NBT.TAG_COMPOUND)
        pending.clear()
        for (index in 0 until outputs.tagCount()) {
            ItemStack.loadItemStackFromNBT(outputs.getCompoundTagAt(index))?.let(pending::add)
        }
    }

    private fun meshTier(stack: ItemStack): MeshTier? =
        MeshTier.entries.getOrNull(stack.itemDamage)?.takeIf {
            stack.item is StringMesh && it.isAvailable()
        }
}
