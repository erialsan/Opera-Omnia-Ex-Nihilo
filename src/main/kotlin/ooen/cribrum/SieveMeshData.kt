package ooen.cribrum

import com.gtnewhorizon.gtnhlib.util.ItemUtil
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.network.NetworkManager
import net.minecraft.network.play.server.S35PacketUpdateTileEntity
import net.minecraft.tileentity.TileEntity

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

    fun installMesh(stack: ItemStack?) {
        mesh = ItemUtil.copyAmount(1, stack)
        updateInput(null)
    }

    fun contents(): List<ItemStack> = listOfNotNull(mesh?.copy(), input?.copy())

    fun updateInput(input: ItemStack?) {
        this.input = ItemUtil.copyAmount(1, input)
        progress = 0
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
