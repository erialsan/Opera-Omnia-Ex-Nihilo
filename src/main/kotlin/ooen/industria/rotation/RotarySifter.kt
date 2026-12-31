package ooen.industria.rotation

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import net.minecraft.item.ItemStack
import net.minecraftforge.common.util.ForgeDirection
import ooen.core.blockExists
import ooen.core.blockPos
import ooen.core.getBlock
import ooen.core.getTileEntity
import ooen.cribrum.Sieve
import ooen.cribrum.SieveMeshData
import ooen.cribrum.SieveRecipes
import ooen.cribrum.hasWaterAbove

private const val SIFTER_RADIUS = 2

internal class RotarySifter : RotaryMachine("rotary_sifter") {
    override fun accepts(stack: ItemStack): Boolean =
        SieveRecipes.acceptsInput(stack, hasWater = true)

    override fun canWork(): Boolean = hasSieveAbove()

    internal fun hasSieveAbove(): Boolean = sieveAt(blockPos().up()) != null

    override fun process() {
        val origin = blockPos().up()
        val pending = ArrayDeque<BlockPos>()
        val visited = mutableSetOf<BlockPos>()
        pending.add(origin)
        while (pending.isNotEmpty()) {
            val position = pending.removeFirst()
            if (visited.add(position)) visit(origin, position, pending)
        }
    }

    private fun visit(
        origin: BlockPos,
        position: BlockPos,
        pending: ArrayDeque<BlockPos>,
    ) {
        if (
            position.x - origin.x !in -SIFTER_RADIUS..SIFTER_RADIUS ||
                position.z - origin.z !in -SIFTER_RADIUS..SIFTER_RADIUS
        ) {
            return
        }
        val (sieve, data) = sieveAt(position) ?: return
        data.transferOutput(::storeOutput)
        load(sieve, data)
        if (sieve.siftMechanically(data)) data.transferOutput(::storeOutput)
        for (direction in ForgeDirection.VALID_DIRECTIONS) {
            if (direction.offsetY == 0) pending.add(position.offset(direction))
        }
    }

    private fun load(
        sieve: Sieve,
        data: SieveMeshData,
    ) {
        val stack = input ?: return
        val tier = data.tier ?: return
        if (
            data.input == null &&
                !data.hasPendingOutput &&
                sieve.recipeInput(stack, tier, data.hasWaterAbove()) != null
        ) {
            data.updateInput(stack)
            consumeInput()
        }
    }

    private fun sieveAt(pos: BlockPos): Pair<Sieve, SieveMeshData>? {
        if (!worldObj.blockExists(pos)) return null
        val sieve = (worldObj.getBlock(pos) as? Sieve)?.takeUnless { it.compressed }
        val tile = worldObj.getTileEntity(pos) as? SieveMeshData
        return if (sieve != null && tile != null) sieve to tile else null
    }
}
