package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.BlockFalling
import net.minecraft.item.ItemStack
import net.minecraft.world.IBlockAccess
import ooen.cribrum.SieveRecipes
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.extraLavaReactions
import ooen.malleus.Malleus

internal const val AE2_MOD_ID = "appliedenergistics2"
private const val SKY_STONE_DUST = 45
private const val CRUSHED_SKY_STONE = "crushed_sky_stone"

internal fun registerAe2Recipes() {
    val skyStone = GameRegistry.findBlock(AE2_MOD_ID, "tile.BlockSkyStone") ?: return
    val materials = GameRegistry.findItem(AE2_MOD_ID, "item.ItemMultiMaterial") ?: return
    val crushed = CrushedSkyStone().setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerBlock(crushed, CRUSHED_SKY_STONE)
    Malleus.registerCrushing(skyStone, 0, crushed)
    extraLavaReactions.add(ItemStack(materials, 1, SKY_STONE_DUST) to ItemStack(skyStone))
    SieveRecipes.addRecipeResource("/ooen/nexus/ae2_sieve_drops.json")
}

private class CrushedSkyStone : BlockFalling() {
    init {
        setBlockName("ooen.$CRUSHED_SKY_STONE")
        setBlockTextureName("minecraft:gravel")
        setHardness(0.7f)
        setStepSound(Block.soundTypeGravel)
        setHarvestLevel("shovel", 0)
    }

    @SideOnly(Side.CLIENT) override fun getRenderColor(metadata: Int): Int = 0x80808C

    @SideOnly(Side.CLIENT)
    override fun colorMultiplier(world: IBlockAccess, x: Int, y: Int, z: Int): Int =
        getRenderColor(0)
}
