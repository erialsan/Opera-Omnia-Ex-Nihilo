package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.ShapelessOreRecipe
import ooen.cribrum.SieveRecipes
import ooen.fundamentum.BARREL_LAVA
import ooen.fundamentum.ExtraBarrelReaction
import ooen.fundamentum.extraBarrelReactions
import ooen.malleus.Malleus

internal const val AE2_MOD_ID = "appliedenergistics2"
private const val PURE_CERTUS_QUARTZ = 10
private const val CALCULATION_PRESS = 13
private const val ENGINEERING_PRESS = 14
private const val LOGIC_PRESS = 15
private const val SILICON_PRESS = 19
private const val SKY_STONE_DUST = 45
private const val CRUSHED_SKY_STONE = "crushed_sky_stone"

internal fun registerAe2Recipes() {
    val materials = GameRegistry.findItem(AE2_MOD_ID, "item.ItemMultiMaterial") ?: return
    registerPressRecipes(materials)

    val skyStone = GameRegistry.findBlock(AE2_MOD_ID, "tile.BlockSkyStone") ?: return
    Malleus.registerCrushedRock(skyStone, CRUSHED_SKY_STONE, 0x80808C)
    extraBarrelReactions.add(
        ExtraBarrelReaction(
            BARREL_LAVA,
            ItemStack(materials, 1, SKY_STONE_DUST),
            ItemStack(skyStone),
        )
    )
    SieveRecipes.addRecipeResource("/ooen/nexus/ae2_sieve_drops.json")
}

private fun registerPressRecipes(materials: Item) {
    val ingredients =
        mapOf(
            LOGIC_PRESS to Items.gold_ingot,
            CALCULATION_PRESS to ItemStack(materials, 1, PURE_CERTUS_QUARTZ),
            ENGINEERING_PRESS to Items.diamond,
            SILICON_PRESS to "itemSilicon",
        )
    for ((press, ingredient) in ingredients) {
        GameRegistry.addRecipe(
            ShapelessOreRecipe(ItemStack(materials, 1, press), Blocks.iron_block, ingredient)
        )
    }
}
