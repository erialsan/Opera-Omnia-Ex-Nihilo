package ooen.malleus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.item.Item
import ooen.fundamentum.Fundamentum

internal fun registerIceShard() {
    val shard =
        Item()
            .setUnlocalizedName("ooen.ice_shard")
            .setTextureName("ooen_malleus:ice_shard")
            .setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerItem(shard, "ice_shard")
}
