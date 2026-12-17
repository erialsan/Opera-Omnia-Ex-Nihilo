package ooen.industria.rotation

import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection

private const val SHAFT_REACH = 16

internal enum class RotationAxis(
    val dx: Int,
    val dz: Int,
    val perpendicularX: Int,
    val perpendicularZ: Int,
) {
    Z(0, 1, 1, 0),
    X(1, 0, 0, 1);

    fun connects(side: ForgeDirection): Boolean =
        side.offsetY == 0 && (side.offsetX != 0 && dx != 0 || side.offsetZ != 0 && dz != 0)

    companion object {
        fun from(metadata: Int): RotationAxis = if (metadata == X.ordinal) X else Z
    }
}

internal fun World.wheelTorque(
    x: Int,
    y: Int,
    z: Int,
    axis: RotationAxis,
): Int {
    fun liquid(sign: Int): Int {
        val sideX = x + sign * axis.perpendicularX
        val sideZ = z + sign * axis.perpendicularZ
        return if (blockExists(sideX, y, sideZ) && getBlock(sideX, y, sideZ).material.isLiquid) {
            1
        } else {
            0
        }
    }
    return liquid(-1) - liquid(1)
}

internal fun World.rotaryPower(
    x: Int,
    y: Int,
    z: Int,
    axis: RotationAxis,
): Int = shaftPower(x, y, z, axis, -1) + shaftPower(x, y, z, axis, 1)

private fun World.shaftPower(
    x: Int,
    y: Int,
    z: Int,
    axis: RotationAxis,
    direction: Int,
): Int {
    var torque = 0
    for (step in 1..SHAFT_REACH) {
        val shaftX = x + step * direction * axis.dx
        val shaftZ = z + step * direction * axis.dz
        val member = transmittingBlock(shaftX, y, shaftZ, axis) ?: break
        if (member.part == RotaryPart.WHEEL) torque += wheelTorque(shaftX, y, shaftZ, axis)
    }
    return torque
}

private fun World.transmittingBlock(
    x: Int,
    y: Int,
    z: Int,
    axis: RotationAxis,
): RotaryBlock? {
    if (!blockExists(x, y, z)) return null
    return (getBlock(x, y, z) as? RotaryBlock)?.takeIf {
        it.conducts && RotationAxis.from(getBlockMetadata(x, y, z)) == axis
    }
}
