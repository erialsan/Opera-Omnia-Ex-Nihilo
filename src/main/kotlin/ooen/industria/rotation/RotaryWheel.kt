package ooen.industria.rotation

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.AxisAlignedBB

internal class RotaryWheel : TileEntity() {
    val animation = RotaryAnimation()

    @SideOnly(Side.CLIENT)
    override fun getRenderBoundingBox(): AxisAlignedBB =
        AxisAlignedBB.getBoundingBox(
            xCoord.toDouble(),
            yCoord.toDouble(),
            zCoord.toDouble(),
            xCoord + 1.0,
            yCoord + 1.0,
            zCoord + 1.0,
        )

    override fun updateEntity() {
        val world = worldObj
        if (!world.isRemote) return
        animation.tick {
            val axis = RotationAxis.from(world.getBlockMetadata(xCoord, yCoord, zCoord))
            world.wheelTorque(xCoord, yCoord, zCoord, axis) +
                world.rotaryPower(xCoord, yCoord, zCoord, axis)
        }
    }
}
