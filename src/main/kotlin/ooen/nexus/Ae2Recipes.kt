package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.item.ItemStack
import ooen.cribrum.SieveRecipes
import ooen.fundamentum.extraLavaReactions
import ooen.malleus.Malleus

internal const val AE2_MOD_ID = "appliedenergistics2"
private const val SKY_STONE_DUST = 45
private const val CRUSHED_SKY_STONE = "crushed_sky_stone"

internal fun registerAe2Recipes() {
    val skyStone = GameRegistry.findBlock(AE2_MOD_ID, "tile.BlockSkyStone") ?: return
    val materials = GameRegistry.findItem(AE2_MOD_ID, "item.ItemMultiMaterial") ?: return
    Malleus.registerCrushedRock(skyStone, CRUSHED_SKY_STONE, 0x80808C)
    extraLavaReactions.add(ItemStack(materials, 1, SKY_STONE_DUST) to ItemStack(skyStone))
    SieveRecipes.addRecipeResource("/ooen/nexus/ae2_sieve_drops.json")
}
