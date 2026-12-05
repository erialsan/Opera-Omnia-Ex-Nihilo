package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.concreteOreStacks

private const val CLAY_DURABILITY = 256
private const val STONE_VARIANT_DURABILITY = 512
private const val BLAZE_DURABILITY = 1024
private const val CLAY_SPEED = 4f
private const val STONE_VARIANT_SPEED = 6f
private const val BLAZE_SPEED = 8f
private const val FIRING_XP = 0.1f

internal fun registerCreatioCrooks() {
    val clay = createCrook("clay_crook", CLAY_DURABILITY, CLAY_SPEED, ItemStack(Items.clay_ball))
    val unfired = Item().setMaxStackSize(1)
    registerCrookItem(unfired, "unfired_clay_crook")
    registerCrookRecipe(unfired, Items.clay_ball)
    GameRegistry.addSmelting(unfired, ItemStack(clay), FIRING_XP)

    val netherrack = ItemStack(Blocks.netherrack)
    registerCrookRecipe(
        createCrook("netherrack_crook", STONE_VARIANT_DURABILITY, STONE_VARIANT_SPEED, netherrack),
        netherrack,
    )
    val blaze = ItemStack(Items.blaze_rod)
    registerCrookRecipe(createCrook("blaze_crook", BLAZE_DURABILITY, BLAZE_SPEED, blaze), blaze)
}

internal fun registerCreatioOptionalCrooks() {
    registerOptionalCrook("purpur_crook", "popped_chorus_fruit", "foodChorusFruitPopped")
    registerOptionalCrook("prismarine_crook", "prismarine_shard", "gemPrismarine")
}

private fun registerOptionalCrook(id: String, itemId: String, ore: String) {
    val etFuturum = GameRegistry.findItem("etfuturum", itemId)?.let(::ItemStack)
    val material = etFuturum ?: concreteOreStacks(ore).firstOrNull() ?: return
    registerCrookRecipe(
        createCrook(id, STONE_VARIANT_DURABILITY, STONE_VARIANT_SPEED, material),
        material,
    )
}

private fun createCrook(id: String, durability: Int, speed: Float, material: ItemStack): Crook =
    object : Crook(durability, speed) {
            override fun getIsRepairable(tool: ItemStack, ingredient: ItemStack): Boolean =
                OreDictionary.itemMatches(material, ingredient, false)
        }
        .also { registerCrookItem(it, id) }

private fun registerCrookItem(item: Item, id: String) {
    item
        .setUnlocalizedName("ooen.$id")
        .setTextureName("ooen_fundamentum:$id")
        .setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerItem(item, id)
}

private fun registerCrookRecipe(item: Item, material: Any) {
    GameRegistry.addRecipe(ShapedOreRecipe(ItemStack(item), "MM", " M", " M", 'M', material))
}
