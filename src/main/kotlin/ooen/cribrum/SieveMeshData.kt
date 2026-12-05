package ooen.cribrum

import com.gtnewhorizon.gtnhlib.util.ItemUtil
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.nbt.NBTTagList
import net.minecraft.network.NetworkManager
import net.minecraft.network.play.server.S35PacketUpdateTileEntity
import net.minecraft.tileentity.TileEntity
import net.minecraftforge.common.util.Constants.NBT
import ooen.collectBlockOutput

private const val SIFT_INTERVAL_TICKS = 4
internal const val SIFT_COMPLETE_PROGRESS = 100

internal class SieveMeshData : TileEntity() {
    var mesh: ItemStack? = null
        private set

    val tier: MeshTier?
        get() = mesh?.let { MeshTier.fromMetadata(it.itemDamage) }

    var input: ItemStack? = null
        private set

    var progress = 0
        private set

    private var nextSiftTick = 0L
    private val pendingOutput = mutableListOf<ItemStack>()
    private var collecting = false

    val hasPendingOutput: Boolean
        get() = pendingOutput.isNotEmpty()

    fun installMesh(stack: ItemStack?) {
        mesh = ItemUtil.copyAmount(1, stack)
        updateInput(null)
    }

    fun contents(): List<ItemStack> =
        (listOfNotNull(mesh, input) + pendingOutput).map(ItemStack::copy)

    fun removeMesh() {
        pendingOutput.addAll(listOfNotNull(mesh, input))
        installMesh(null)
    }

    fun finishSifting(output: List<ItemStack>) {
        pendingOutput.addAll(output)
        updateInput(null)
    }

    fun collectOutput(player: EntityPlayer) = transferOutput {
        player.collectBlockOutput(worldObj, xCoord, yCoord, zCoord, it)
    }

    fun transferOutput(transfer: (ItemStack) -> ItemStack?) {
        if (collecting || !hasPendingOutput) return
        collecting = true
        var changed = false
        try {
            val output = pendingOutput.listIterator()
            while (output.hasNext()) {
                val stack = output.next()
                val remaining = transfer(stack)
                if (remaining == null) {
                    output.remove()
                    changed = true
                } else if (remaining.stackSize != stack.stackSize) {
                    output.set(remaining)
                    changed = true
                }
            }
        } finally {
            collecting = false
            if (changed) sync()
        }
    }

    fun updateInput(input: ItemStack?) {
        this.input = ItemUtil.copyAmount(1, input)
        progress = 0
        sync()
    }

    private fun sync() {
        markDirty()
        worldObj?.markBlockForUpdate(xCoord, yCoord, zCoord)
    }

    fun advance(amount: Int): Boolean {
        val tick = worldObj.totalWorldTime
        if (tick < nextSiftTick) return false
        nextSiftTick = tick + SIFT_INTERVAL_TICKS
        progress = (progress + amount).coerceAtMost(SIFT_COMPLETE_PROGRESS)
        markDirty()
        return true
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        mesh?.let { tag.setTag("Mesh", it.writeToNBT(NBTTagCompound())) } ?: tag.removeTag("Mesh")
        input?.let { tag.setTag("Input", it.writeToNBT(NBTTagCompound())) }
            ?: tag.removeTag("Input")
        tag.setInteger("Progress", progress)
        if (hasPendingOutput) {
            val outputs = NBTTagList()
            for (stack in pendingOutput) outputs.appendTag(stack.writeToNBT(NBTTagCompound()))
            tag.setTag("PendingOutput", outputs)
        } else {
            tag.removeTag("PendingOutput")
        }
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)

        fun readStack(key: String) =
            ItemStack.loadItemStackFromNBT(tag.getCompoundTag(key))
                ?.takeIf { it.stackSize > 0 }
                ?.apply { stackSize = 1 }
        mesh =
            readStack("Mesh")?.takeIf {
                it.item is StringMesh && MeshTier.fromMetadata(it.itemDamage) != null
            }
        input = if (mesh == null) null else readStack("Input")
        progress =
            if (input == null) 0
            else tag.getInteger("Progress").coerceIn(0, SIFT_COMPLETE_PROGRESS - 1)
        pendingOutput.clear()
        val outputs = tag.getTagList("PendingOutput", NBT.TAG_COMPOUND)
        for (index in 0..<outputs.tagCount()) {
            val stack = ItemStack.loadItemStackFromNBT(outputs.getCompoundTagAt(index))
            if (stack != null && stack.stackSize > 0) pendingOutput.add(stack)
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
