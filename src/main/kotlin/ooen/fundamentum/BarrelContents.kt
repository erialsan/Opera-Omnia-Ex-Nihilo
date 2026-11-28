package ooen.fundamentum

import net.minecraft.init.Blocks
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.network.NetworkManager
import net.minecraft.network.play.server.S35PacketUpdateTileEntity
import net.minecraft.tileentity.TileEntity
import net.minecraftforge.common.util.ForgeDirection

internal const val WITCH_WATER_SECONDS = 30

internal class BarrelContents : TileEntity() {
    private var soakedSeconds = 0
    private var ticksUntilCheck = 20

    val isWitchWater: Boolean
        get() = soakedSeconds == WITCH_WATER_SECONDS

    override fun updateEntity() {
        if (worldObj.isRemote || isWitchWater || --ticksUntilCheck > 0) return
        ticksUntilCheck = 20
        val hasMycelium =
            ForgeDirection.VALID_DIRECTIONS.any { side ->
                val x = xCoord + side.offsetX
                val y = yCoord + side.offsetY
                val z = zCoord + side.offsetZ
                worldObj.blockExists(x, y, z) && worldObj.getBlock(x, y, z) == Blocks.mycelium
            }
        val next = if (hasMycelium) soakedSeconds + 1 else 0
        if (next == soakedSeconds) return
        if (next == WITCH_WATER_SECONDS) makeWitchWater()
        else {
            soakedSeconds = next
            markDirty()
        }
    }

    fun makeWitchWater() {
        soakedSeconds = WITCH_WATER_SECONDS
        markDirty()
        worldObj.markBlockForUpdate(xCoord, yCoord, zCoord)
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setInteger("SoakedSeconds", soakedSeconds)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        soakedSeconds = tag.getInteger("SoakedSeconds").coerceIn(0, WITCH_WATER_SECONDS)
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
