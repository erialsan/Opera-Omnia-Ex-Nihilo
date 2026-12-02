package ooen.malleus

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.BlockFalling
import net.minecraft.world.IBlockAccess
import ooen.fundamentum.Fundamentum

private const val CRUSHED_ROCK_HARDNESS = 0.7f

internal class CrushedRock(
    id: String,
    private val color: Int,
) : BlockFalling() {
    init {
        setBlockName("ooen.$id")
        setBlockTextureName("minecraft:gravel")
        setHardness(CRUSHED_ROCK_HARDNESS)
        setStepSound(soundTypeGravel)
        setHarvestLevel("shovel", 0)
        setCreativeTab(Fundamentum.creativeTab)
    }

    @SideOnly(Side.CLIENT) override fun getRenderColor(metadata: Int): Int = color

    @SideOnly(Side.CLIENT)
    override fun colorMultiplier(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ): Int = color
}
