package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.item.Item
import net.minecraft.item.ItemBlock
import net.minecraft.item.ItemStack
import net.minecraft.world.IBlockAccess
import ooen.BundledJson
import ooen.cribrum.SieveRecipes
import ooen.fundamentum.Fundamentum

private const val DIRT_COLOR = 0x855AFF
private const val SIEVE_DROPS = "/ooen/nexus/magical_dirt_sieve_drops.json"

internal fun registerMagicalDirt() {
    val hasSapling =
        BundledJson.readArray(SIEVE_DROPS).any { element ->
            Item.itemRegistry.getObject(element.asJsonObject.get("output").asString) is Item
        }
    if (!hasSapling) return
    GameRegistry.registerBlock(MagicalDirt(), MagicalDirtItem::class.java, "magical_dirt")
    SieveRecipes.addRecipeResource(SIEVE_DROPS)
}

internal class MagicalDirt : Block(Material.ground) {
    init {
        setBlockName("ooen.magical_dirt")
        setBlockTextureName("minecraft:dirt")
        setHardness(0.5f)
        setStepSound(soundTypeGravel)
        setHarvestLevel("shovel", 0)
        setCreativeTab(Fundamentum.creativeTab)
    }

    @SideOnly(Side.CLIENT) override fun getRenderColor(metadata: Int): Int = DIRT_COLOR

    @SideOnly(Side.CLIENT)
    override fun colorMultiplier(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ): Int = DIRT_COLOR
}

internal class MagicalDirtItem(block: Block) : ItemBlock(block) {
    @SideOnly(Side.CLIENT)
    override fun getColorFromItemStack(
        stack: ItemStack,
        pass: Int,
    ): Int = DIRT_COLOR
}
