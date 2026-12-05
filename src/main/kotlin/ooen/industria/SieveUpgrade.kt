package ooen.industria

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import ooen.fundamentum.Fundamentum

internal const val MAX_SIEVE_UPGRADES = 3

internal enum class SieveUpgrade(
    val id: String,
    private val ingredient: Item,
    texture: String,
    val limit: Int = MAX_SIEVE_UPGRADES,
) {
    SPEED("sieve_speed_upgrade", Items.gold_ingot, "clock"),
    FORTUNE("sieve_fortune_upgrade", Items.diamond, "emerald"),
    COMPRESSION("compression_upgrade", Item.getItemFromBlock(Blocks.piston), "comparator", 1);

    val item: Item =
        Item()
            .setUnlocalizedName("ooen.$id")
            .setTextureName(texture)
            .setCreativeTab(Fundamentum.creativeTab)
            .setMaxStackSize(limit)

    fun register() {
        GameRegistry.registerItem(item, id)
        GameRegistry.addShapedRecipe(
            ItemStack(item),
            "IRI",
            "RCR",
            "IRI",
            'I',
            Items.iron_ingot,
            'R',
            Items.redstone,
            'C',
            ingredient,
        )
    }
}
