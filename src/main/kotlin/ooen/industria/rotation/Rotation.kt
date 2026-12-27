package ooen.industria.rotation

import com.gtnewhorizon.gtnhlib.blockpos.IBlockPos
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import ooen.core.blockExists
import ooen.core.getBlock
import ooen.core.getBlockMetadata

private const val SHAFT_REACH = 16
private const val QUARTER_TURN = 90f
private const val HALF_TURN = 180f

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
        fun from(metadata: Int): RotationAxis = if (metadata and 1 == X.ordinal) X else Z
    }
}

internal enum class RotaryFacing(
    val axis: RotationAxis,
    val direction: ForgeDirection,
    val yawDegrees: Float,
    val spinDirection: Float,
) {
    // Ordinality keeps 0=Z and 1=X compatible with RotationAxis metadata checks.
    // OpenGL +Y rotation turns local +Z toward: 0=+Z(SOUTH), 90=+X(EAST), 180=-Z(NORTH),
    // -90=-X(WEST).
    SOUTH(RotationAxis.Z, ForgeDirection.SOUTH, 0f, 1f),
    EAST(RotationAxis.X, ForgeDirection.EAST, QUARTER_TURN, 1f),
    NORTH(RotationAxis.Z, ForgeDirection.NORTH, HALF_TURN, -1f),
    WEST(RotationAxis.X, ForgeDirection.WEST, -QUARTER_TURN, -1f);

    companion object {
        fun from(metadata: Int): RotaryFacing = entries.getOrElse(metadata and 3) { SOUTH }

        fun fromDirection(direction: ForgeDirection): RotaryFacing? = entries.firstOrNull {
            it.direction == direction
        }
    }
}

internal fun World.wheelTorque(
    pos: IBlockPos,
    axis: RotationAxis,
): Int {
    fun liquid(sign: Int): Int {
        val side = pos.offset(sign * axis.perpendicularX, 0, sign * axis.perpendicularZ)
        return if (blockExists(side) && getBlock(side).material.isLiquid) 1 else 0
    }
    return liquid(-1) - liquid(1)
}

internal fun World.rotaryPower(
    pos: IBlockPos,
    axis: RotationAxis,
): Int = shaftPower(pos, axis, -1) + shaftPower(pos, axis, 1)

private fun World.shaftPower(
    pos: IBlockPos,
    axis: RotationAxis,
    direction: Int,
): Int {
    var torque = 0
    for (step in 1..SHAFT_REACH) {
        val shaft = pos.offset(step * direction * axis.dx, 0, step * direction * axis.dz)
        val member = transmittingBlock(shaft, axis) ?: break
        if (member.part == RotaryPart.WHEEL) torque += wheelTorque(shaft, axis)
    }
    return torque
}

private fun World.transmittingBlock(
    pos: IBlockPos,
    axis: RotationAxis,
): RotaryBlock? {
    if (!blockExists(pos)) return null
    return (getBlock(pos) as? RotaryBlock)?.takeIf {
        it.conducts && RotationAxis.from(getBlockMetadata(pos)) == axis
    }
}
