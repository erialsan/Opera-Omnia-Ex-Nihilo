package ooen.industria

import java.util.Random
import net.minecraft.block.Block
import net.minecraft.item.ItemStack
import ooen.cribrum.MeshTier
import ooen.cribrum.SieveRecipes
import ooen.cribrum.StringMesh

internal class AutoSieveTile : AutoMachineTile<Pair<Block, MeshTier>>("auto_sieve") {
    override fun acceptsInput(stack: ItemStack): Boolean =
        MeshTier.entries.any { it.isAvailable() && SieveRecipes.inputFor(stack, it, false) != null }

    override fun acceptsTool(stack: ItemStack): Boolean = meshTier(stack) != null

    override fun findRecipe(input: ItemStack, tool: ItemStack): Pair<Block, MeshTier>? {
        val tier = meshTier(tool) ?: return null
        val block = SieveRecipes.inputFor(input, tier, false) ?: return null
        return block to tier
    }

    override fun roll(
        recipe: Pair<Block, MeshTier>,
        random: Random,
        fortune: Int,
    ): List<ItemStack> = SieveRecipes.roll(recipe.first, recipe.second, random, fortune)

    private fun meshTier(stack: ItemStack): MeshTier? =
        MeshTier.entries.getOrNull(stack.itemDamage)?.takeIf {
            stack.item is StringMesh && it.isAvailable()
        }
}
