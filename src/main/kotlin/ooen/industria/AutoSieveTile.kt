package ooen.industria

import java.util.Random
import net.minecraft.item.ItemStack
import ooen.cribrum.MeshTier
import ooen.cribrum.SieveRecipes
import ooen.cribrum.StringMesh

internal class AutoSieveTile : AutoMachineTile<Pair<SieveRecipes.Input, MeshTier>>("auto_sieve") {
    override fun acceptsInput(stack: ItemStack): Boolean =
        MeshTier.entries.any { it.isAvailable() && SieveRecipes.inputFor(stack, it) != null }

    override fun acceptsTool(stack: ItemStack): Boolean = meshTier(stack) != null

    override fun findRecipe(
        input: ItemStack,
        tool: ItemStack,
    ): Pair<SieveRecipes.Input, MeshTier>? {
        val tier = meshTier(tool) ?: return null
        val recipeInput = SieveRecipes.inputFor(input, tier) ?: return null
        return recipeInput to tier
    }

    override fun roll(
        recipe: Pair<SieveRecipes.Input, MeshTier>,
        random: Random,
        tool: ItemStack,
    ): List<ItemStack> = buildList {
        SieveRecipes.roll(recipe.first, recipe.second, random, tool) { add(it) }
    }

    private fun meshTier(stack: ItemStack): MeshTier? =
        MeshTier.entries.getOrNull(stack.itemDamage)?.takeIf {
            stack.item is StringMesh && it.isAvailable()
        }
}
