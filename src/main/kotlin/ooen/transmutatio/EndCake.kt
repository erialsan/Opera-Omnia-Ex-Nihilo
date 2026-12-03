package ooen.transmutatio

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.BlockCake
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.ChunkCoordinates
import net.minecraft.world.World

private const val LAST_SLICE_METADATA = 6
private const val SLICE_SATURATION = 0.1f

internal class EndCake : BlockCake() {
    init {
        setBlockName("ooen.end_cake")
        setBlockTextureName("ooen_transmutatio:end_cake")
        setHardness(0.5f)
        setStepSound(soundTypeCloth)
    }

    @SideOnly(Side.CLIENT)
    override fun getItem(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): Item = Item.getItemFromBlock(this)

    // Only right-clicking the cake can eat it or activate the portal.
    override fun onBlockClicked(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        player: EntityPlayer,
    ) {}

    override fun onBlockActivated(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        player: EntityPlayer,
        side: Int,
        hitX: Float,
        hitY: Float,
        hitZ: Float,
    ): Boolean {
        val held = player.currentEquippedItem
        val pos = ChunkCoordinates(x, y, z)
        val bites = world.getBlockMetadata(x, y, z)
        return if (held != null) refill(world, pos, bites, held) else eat(world, pos, bites, player)
    }

    private fun refill(world: World, pos: ChunkCoordinates, bites: Int, held: ItemStack): Boolean {
        if (held.item != Items.ender_eye || bites <= 0) return false
        if (
            !world.isRemote &&
                world.setBlockMetadataWithNotify(pos.posX, pos.posY, pos.posZ, bites - 1, 3)
        ) {
            held.stackSize--
        }
        return true
    }

    private fun eat(
        world: World,
        pos: ChunkCoordinates,
        bites: Int,
        player: EntityPlayer,
    ): Boolean {
        val canTravel = player.ridingEntity == null && player.dimension != 1
        return when {
            player.capabilities.isCreativeMode && canTravel -> {
                if (!world.isRemote) player.travelToDimension(1)
                true
            }
            player.dimension == 1 || !player.canEat(false) -> false
            else -> {
                if (!world.isRemote && consumeSlice(world, pos, bites)) {
                    player.foodStats.addStats(2, SLICE_SATURATION)
                    if (canTravel) player.travelToDimension(1)
                }
                true
            }
        }
    }

    private fun consumeSlice(world: World, pos: ChunkCoordinates, bites: Int): Boolean =
        if (bites < LAST_SLICE_METADATA) {
            world.setBlockMetadataWithNotify(pos.posX, pos.posY, pos.posZ, bites + 1, 3)
        } else {
            world.setBlockToAir(pos.posX, pos.posY, pos.posZ)
        }
}
