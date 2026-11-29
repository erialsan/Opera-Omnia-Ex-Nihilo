package ooen.cribrum

import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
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
        if (
            side != ForgeDirection.UP.ordinal ||
                stack.stackSize <= 0 ||
                y !in 0 until world.height - 1
        ) {
            return false
        }
        val plantY = y + 1
        if (world.getBlock(x, y, z) != Blocks.dirt || !world.isAirBlock(x, plantY, z)) return false
        if (
            !world.canMineBlock(player, x, y, z) ||
                !world.canMineBlock(player, x, plantY, z) ||
                !player.canPlayerEdit(x, y, z, side, stack) ||
                !player.canPlayerEdit(x, plantY, z, side, stack)
        ) {
            return false
        }
        val candidates = saplings.filter { it.canPlaceBlockAt(world, x, plantY, z) }
        if (candidates.isEmpty()) return false
        if (world.isRemote) return true
        val sapling = candidates.singleOrNull() ?: candidates[world.rand.nextInt(candidates.size)]
        if (!world.setBlock(x, plantY, z, sapling, metadata, 3)) return false
        if (!player.capabilities.isCreativeMode) stack.stackSize--
        return true
    }
}
