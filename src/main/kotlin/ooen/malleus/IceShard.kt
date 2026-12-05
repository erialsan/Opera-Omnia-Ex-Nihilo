package ooen.malleus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import ooen.fundamentum.Fundamentum

internal fun registerIceShard() {
    val shard =
        Item()
            .setUnlocalizedName("ooen.ice_shard")
            .setTextureName("ooen_malleus:ice_shard")
            .setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerItem(shard, "ice_shard")
    GameRegistry.addShapedRecipe(ItemStack(Blocks.ice), "II", "II", 'I', shard)
    GameRegistry.addShapedRecipe(
        ItemStack(Blocks.packed_ice),
        "I I",
        " S ",
        "I I",
        'I',
        shard,
        'S',
        Blocks.sand,
    )
}
