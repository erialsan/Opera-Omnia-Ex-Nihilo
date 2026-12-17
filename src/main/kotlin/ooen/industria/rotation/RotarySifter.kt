package ooen.industria.rotation

import net.minecraft.item.ItemStack
import net.minecraftforge.common.util.ForgeDirection
import ooen.cribrum.Sieve
import ooen.cribrum.SieveMeshData
import ooen.cribrum.SieveRecipes
import ooen.cribrum.hasWaterAbove

private const val SIFTER_RADIUS = 2

internal class RotarySifter : RotaryMachine("rotary_sifter") {
    override fun accepts(stack: ItemStack): Boolean =
        SieveRecipes.acceptsInput(stack, hasWater = true)

    override fun canWork(): Boolean = sieveAt(xCoord, zCoord) != null

    override fun process() {
        val pending = ArrayDeque<Pair<Int, Int>>()
        val visited = mutableSetOf<Pair<Int, Int>>()
        pending.add(xCoord to zCoord)
        while (pending.isNotEmpty()) {
            val position = pending.removeFirst()
            if (visited.add(position)) visit(position, pending)
        }
    }

    private fun visit(
        position: Pair<Int, Int>,
        pending: ArrayDeque<Pair<Int, Int>>,
    ) {
        val (x, z) = position
        if (
            x - xCoord !in -SIFTER_RADIUS..SIFTER_RADIUS ||
                z - zCoord !in -SIFTER_RADIUS..SIFTER_RADIUS
        ) {
            return
        }
        val (sieve, data) = sieveAt(x, z) ?: return
        data.transferOutput(::storeOutput)
        load(sieve, data)
        if (sieve.siftMechanically(data)) data.transferOutput(::storeOutput)
        for (direction in ForgeDirection.VALID_DIRECTIONS) {
            if (direction.offsetY == 0) {
                pending.add((x + direction.offsetX) to (z + direction.offsetZ))
            }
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

    private fun sieveAt(
        x: Int,
        z: Int,
    ): Pair<Sieve, SieveMeshData>? {
        val y = yCoord + 1
        if (!worldObj.blockExists(x, y, z)) return null
        val sieve = (worldObj.getBlock(x, y, z) as? Sieve)?.takeUnless { it.compressed }
        val tile = worldObj.getTileEntity(x, y, z) as? SieveMeshData
        return if (sieve != null && tile != null) sieve to tile else null
    }
}
