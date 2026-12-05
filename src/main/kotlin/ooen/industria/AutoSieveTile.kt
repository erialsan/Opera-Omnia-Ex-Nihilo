package ooen.industria

import java.util.Random
import net.minecraft.item.ItemStack
import ooen.cribrum.MeshTier
import ooen.cribrum.SieveRecipes
import ooen.cribrum.StringMesh

private const val FORTUNE_EXTRA_BATCH_ODDS = 4

internal class AutoSieveTile :
    AutoMachineTile<Pair<SieveRecipes.Input, MeshTier>>("auto_sieve", SieveUpgrade.entries) {
    override fun acceptsInput(stack: ItemStack): Boolean = SieveRecipes.acceptsInput(stack)

    override fun acceptsTool(stack: ItemStack): Boolean = meshTier(stack) != null

    override fun findRecipe(
        input: ItemStack,
        tool: ItemStack?,
    ): Pair<SieveRecipes.Input, MeshTier>? {
        val tier = tool?.let(::meshTier) ?: return null
        val sample = SieveRecipes.Input.fromStack(input) ?: return null
        val recipeInput = SieveRecipes.inputFor(sample, tier) ?: return null
        return recipeInput to tier
    }

    override fun roll(
        recipe: Pair<SieveRecipes.Input, MeshTier>,
        random: Random,
        tool: ItemStack?,
    ): List<ItemStack> {
        var batches = 1
        repeat(upgradeLevel(SieveUpgrade.FORTUNE)) {
            if (random.nextInt(FORTUNE_EXTRA_BATCH_ODDS) == 0) batches++
        }
        return SieveRecipes.roll(recipe.first, recipe.second, random, requireNotNull(tool), batches)
    }

    private fun meshTier(stack: ItemStack): MeshTier? =
        MeshTier.fromMetadata(stack.itemDamage)?.takeIf {
            stack.item is StringMesh && it.isAvailable()
        }
}
