package ooen.industria.rotation

import com.gtnewhorizon.gtnhlib.util.ItemUtil
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import kotlin.math.abs
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraftforge.common.util.ForgeDirection
import ooen.core.blockPos
import ooen.industria.IndustriaConfig
import ooen.malleus.CrushingRecipes
import ooen.vessel.ProcessingInventory

private const val INPUT = 0
private const val FIRST_OUTPUT = 1
private const val SLOT_COUNT = 7
private val SAMPLE_TICKS: Long
    get() = IndustriaConfig.rotary.sampleTicks.toLong()
private val WORK_PER_CYCLE: Int
    get() = IndustriaConfig.rotary.workPerCycle
private const val ROTARY_RENDER_MARGIN = 0.25

internal abstract class RotaryMachine(id: String) :
    ProcessingInventory("tile.ooen.$id.name", SLOT_COUNT) {
    private var work = 0
    val animation = RotaryAnimation()
    private val outputSlots = FIRST_OUTPUT..<SLOT_COUNT
    protected val input: ItemStack?
        get() = getStackInSlot(INPUT)

    internal val inputStack: ItemStack?
        get() = input

    internal val currentTorque: Int
        get() = abs(shaftTorque())

    internal val occupiedOutputCount: Int
        get() = outputSlots.count { getStackInSlot(it) != null }

    protected abstract fun accepts(stack: ItemStack): Boolean

    protected abstract fun canWork(): Boolean

    protected abstract fun process()

    override fun updateEntity() {
        val world = worldObj
        if (world.isRemote) {
            animation.tick { shaftTorque() }
            return
        }
        val activeTick = (world.totalWorldTime + xCoord + zCoord) % SAMPLE_TICKS == 0L
        val power = if (activeTick && canWork()) abs(shaftTorque()) else 0
        if (power == 0) return
        work += power
        val cycles = work / WORK_PER_CYCLE
        work %= WORK_PER_CYCLE
        markDirty()
        repeat(cycles) {
            if (canWork()) process()
        }
    }

    @SideOnly(Side.CLIENT)
    override fun getRenderBoundingBox() =
        super.getRenderBoundingBox()
            .expand(
                ROTARY_RENDER_MARGIN,
                if (this is RotarySifter) 1.0 else 0.0,
                ROTARY_RENDER_MARGIN,
            )

    fun interact(player: EntityPlayer): Boolean {
        val held = player.currentEquippedItem
        return when {
            held == null -> {
                collect(player)
            }

            !accepts(held) -> {
                false
            }

            else -> {
                if (!worldObj.isRemote) {
                    val remainder = store(held, INPUT..INPUT)
                    if (!player.capabilities.isCreativeMode) {
                        held.stackSize = remainder?.stackSize ?: 0
                    }
                }
                true
            }
        }
    }

    private fun collect(player: EntityPlayer): Boolean {
        if (player.isSneaking) return collectSlot(INPUT, player)
        var collected = false
        for (slot in outputSlots) if (collectSlot(slot, player)) collected = true
        return collected
    }

    override fun getAccessibleSlotsFromSide(side: Int): IntArray =
        if (side == ForgeDirection.DOWN.ordinal) {
            outputSlots.toList().toIntArray()
        } else {
            intArrayOf(INPUT)
        }

    override fun isItemValidForSlot(
        slot: Int,
        stack: ItemStack,
    ): Boolean = slot == INPUT && accepts(stack)

    override fun canInsertItem(
        slot: Int,
        stack: ItemStack,
        side: Int,
    ): Boolean = side != ForgeDirection.DOWN.ordinal && isItemValidForSlot(slot, stack)

    override fun canExtractItem(
        slot: Int,
        stack: ItemStack,
        side: Int,
    ): Boolean = side == ForgeDirection.DOWN.ordinal && slot in outputSlots

    protected fun consumeInput() {
        decrStackSize(INPUT, 1)
    }

    protected fun outputEmpty(): Boolean = outputSlots.all { getStackInSlot(it) == null }

    protected fun storeOutput(stack: ItemStack): ItemStack? = store(stack, outputSlots)

    protected fun storeOutputBatch(stacks: List<ItemStack>): Boolean {
        val available = outputSlots.filter { getStackInSlot(it) == null }
        if (stacks.size > available.size) return false
        for ((index, stack) in stacks.withIndex()) setInventorySlotContents(available[index], stack)
        return true
    }

    private fun store(
        stack: ItemStack,
        slots: IntRange,
    ): ItemStack? {
        var remaining = stack.stackSize
        for (slot in slots) {
            val current = getStackInSlot(slot)
            if (current != null && !ItemUtil.areStacksEqual(current, stack)) {
                continue
            }
            val existing = current?.stackSize ?: 0
            val moved = minOf(remaining, minOf(stack.maxStackSize, inventoryStackLimit) - existing)
            if (moved > 0) {
                setInventorySlotContents(slot, stack.copy().apply { stackSize = existing + moved })
                remaining -= moved
                if (remaining == 0) return null
            }
        }
        return stack.copy().apply { stackSize = remaining }
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setInteger("RotationWork", work)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        work = tag.getInteger("RotationWork").coerceIn(0, WORK_PER_CYCLE - 1)
    }
}

private fun TileEntity.shaftTorque(): Int =
    worldObj.rotaryPower(
        blockPos(),
        RotationAxis.from(worldObj.getBlockMetadata(xCoord, yCoord, zCoord)),
    )

internal class RotaryGrinder : RotaryMachine("rotary_grinder") {
    override fun accepts(stack: ItemStack): Boolean = crushingRecipe(stack) != null

    override fun canWork(): Boolean = input?.let(::accepts) == true && outputEmpty()

    override fun process() {
        val recipe = input?.let(::crushingRecipe) ?: return
        val result = recipe.roll(worldObj.rand, fortune = 0)
        if (storeOutputBatch(result)) consumeInput()
    }

    private fun crushingRecipe(stack: ItemStack) =
        CrushingRecipes.find(
            Block.getBlockFromItem(stack.item),
            stack.itemDamage,
            compressed = false,
        )
}
