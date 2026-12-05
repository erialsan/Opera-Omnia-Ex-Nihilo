package ooen.industria.rotation

import net.minecraft.tileentity.TileEntity

private const val DEGREES_PER_TORQUE = 3f
private const val FULL_TURN = 360f
private const val TORQUE_SAMPLE_TICKS = 10L

internal class RotaryWheel : TileEntity() {
    private var rotation = 0f
    private var speed = 0f
    private var sampleIn = 0L

    fun angle(partialTick: Float): Float = rotation + speed * partialTick

    override fun updateEntity() {
        val world = worldObj
        if (!world.isRemote) return
        if (sampleIn-- <= 0L) {
            val axis = RotationAxis.from(world.getBlockMetadata(xCoord, yCoord, zCoord))
            val torque =
                world.wheelTorque(xCoord, yCoord, zCoord, axis) +
                    world.rotaryPower(xCoord, yCoord, zCoord, axis)
            speed = torque * DEGREES_PER_TORQUE
            sampleIn = TORQUE_SAMPLE_TICKS
        }
        rotation = (rotation + speed) % FULL_TURN
    }
}
