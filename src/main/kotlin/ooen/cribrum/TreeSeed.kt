package ooen.cribrum

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import ooen.core.canMineBlock
import ooen.core.getBlock
import ooen.core.isAirBlock
import ooen.core.setBlock
import ooen.fundamentum.Fundamentum

internal class TreeSeed(
    id: String,
    texture: String,
    private val saplings: List<Block>,
    private val metadata: Int = 0,
) : Item() {
    init {
        setUnlocalizedName("ooen.$id")
        setTextureName(texture)
        setCreativeTab(Fundamentum.creativeTab)
    }

    override fun onItemUse(
        stack: ItemStack,
        player: EntityPlayer,
        world: World,
        x: Int,
        y: Int,
        z: Int,
        side: Int,
        hitX: Float,
        hitY: Float,
        hitZ: Float,
    ): Boolean {
        if (side != ForgeDirection.UP.ordinal || stack.stackSize <= 0) return false
        val soil = BlockPos(x, y, z)
        return canPlant(world, soil, player, stack) && plantSapling(world, soil, player, stack)
    }

    private fun canPlant(
        world: World,
        soil: BlockPos,
        player: EntityPlayer,
        stack: ItemStack,
    ): Boolean {
        if (soil.y !in 0..<world.height - 1) return false
        val plant = soil.up()
        val clearDirt = world.getBlock(soil) == Blocks.dirt && world.isAirBlock(plant)
        return clearDirt && canEditPlantingColumn(world, soil, player, stack)
    }

    private fun plantSapling(
        world: World,
        soil: BlockPos,
        player: EntityPlayer,
        stack: ItemStack,
    ): Boolean {
        val plant = soil.up()
        val candidates = saplings.filter { it.canPlaceBlockAt(world, plant.x, plant.y, plant.z) }
        return when {
            candidates.isEmpty() -> {
                false
            }

            world.isRemote -> {
                true
            }

            else -> {
                val sapling =
                    candidates.singleOrNull() ?: candidates[world.rand.nextInt(candidates.size)]
                val placed = world.setBlock(plant, sapling, metadata, 3)
                if (placed && !player.capabilities.isCreativeMode) stack.stackSize--
                placed
            }
        }
    }
}

internal fun canEditPlantingColumn(
    world: World,
    soil: BlockPos,
    player: EntityPlayer,
    stack: ItemStack,
): Boolean {
    val above = soil.up()
    val side = ForgeDirection.UP.ordinal
    val canMine = world.canMineBlock(player, soil) && world.canMineBlock(player, above)
    return canMine &&
        player.canPlayerEdit(soil.x, soil.y, soil.z, side, stack) &&
        player.canPlayerEdit(above.x, above.y, above.z, side, stack)
}
