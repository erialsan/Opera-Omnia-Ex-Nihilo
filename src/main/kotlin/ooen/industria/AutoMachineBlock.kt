package ooen.industria

import com.cleanroommc.modularui.factory.GuiFactories
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.world.World

internal open class AutoMachineBlock(
    id: String,
    private val createTile: () -> AutoMachineTile<*>,
) : Block(Material.iron) {
    init {
        setBlockName("ooen.$id")
        setBlockTextureName("iron_block")
        setHardness(3f)
        setStepSound(soundTypeMetal)
        setHarvestLevel("pickaxe", 1)
    }

    override fun isOpaqueCube(): Boolean = false

    override fun renderAsNormalBlock(): Boolean = false

    override fun getRenderType(): Int = -1

    override fun hasTileEntity(metadata: Int): Boolean = true

    override fun createTileEntity(
        world: World,
        metadata: Int,
    ): AutoMachineTile<*> = createTile()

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
        val tile = world.getTileEntity(x, y, z) as? AutoMachineTile<*> ?: return false
        if (player is EntityPlayerMP && !world.isRemote && tile.isUseableByPlayer(player)) {
            GuiFactories.tileEntity().open(player, tile)
        }
        return true
    }

    override fun breakBlock(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        block: Block,
        metadata: Int,
    ) {
        if (!world.isRemote) {
            val tile = world.getTileEntity(x, y, z) as? AutoMachineTile<*>
            tile?.removeContents()?.forEach { dropBlockAsItem(world, x, y, z, it) }
        }
        super.breakBlock(world, x, y, z, block, metadata)
    }
}
