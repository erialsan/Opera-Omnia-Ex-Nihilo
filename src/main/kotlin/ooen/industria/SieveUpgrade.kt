package ooen.industria

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.item.Item
import ooen.fundamentum.Fundamentum

internal const val MAX_SIEVE_UPGRADES = 3

internal enum class SieveUpgrade(
    val id: String,
    val limit: Int = MAX_SIEVE_UPGRADES,
) {
    SPEED("sieve_speed_upgrade"),
    FORTUNE("sieve_fortune_upgrade"),
    COMPRESSION("compression_upgrade", limit = 1);

    val item: Item =
        Item()
            .setUnlocalizedName("ooen.$id")
            .setTextureName("ooen_industria:$id")
            .setCreativeTab(Fundamentum.creativeTab)
            .setMaxStackSize(limit)

    fun register() {
        GameRegistry.registerItem(item, id)
    }
}
