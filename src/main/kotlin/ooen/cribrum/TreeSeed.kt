package ooen.cribrum

import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.ChunkCoordinates
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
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
        val soil = ChunkCoordinates(x, y, z)
        return canPlant(world, soil, player, stack) && plantSapling(world, soil, player, stack)
    }

    private fun canPlant(
        world: World,
        soil: ChunkCoordinates,
        player: EntityPlayer,
        stack: ItemStack,
    ): Boolean {
        val x = soil.posX
        val y = soil.posY
        val z = soil.posZ
        if (y !in 0 until world.height - 1) return false
        val plantY = y + 1
        val clearDirt = world.getBlock(x, y, z) == Blocks.dirt && world.isAirBlock(x, plantY, z)
        return clearDirt && canEditPlantingColumn(world, soil, player, stack)
    }

    private fun plantSapling(
        world: World,
        soil: ChunkCoordinates,
        player: EntityPlayer,
        stack: ItemStack,
    ): Boolean {
        val x = soil.posX
        val plantY = soil.posY + 1
        val z = soil.posZ
        val candidates = saplings.filter { it.canPlaceBlockAt(world, x, plantY, z) }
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
                val placed = world.setBlock(x, plantY, z, sapling, metadata, 3)
                if (placed && !player.capabilities.isCreativeMode) stack.stackSize--
                placed
            }
        }
    }
}

internal fun canEditPlantingColumn(
    world: World,
    soil: ChunkCoordinates,
    player: EntityPlayer,
    stack: ItemStack,
): Boolean {
    val x = soil.posX
    val y = soil.posY
    val z = soil.posZ
    val side = ForgeDirection.UP.ordinal
    val canMine = world.canMineBlock(player, x, y, z) && world.canMineBlock(player, x, y + 1, z)
    return canMine &&
        player.canPlayerEdit(x, y, z, side, stack) &&
        player.canPlayerEdit(x, y + 1, z, side, stack)
}
