package ooen.industria

import java.util.Random
import net.minecraft.block.Block
import net.minecraft.item.ItemStack
import ooen.malleus.CrushingRecipe
import ooen.malleus.Hammer
import ooen.malleus.Malleus

internal class AutoHammerTile : AutoMachineTile<CrushingRecipe>("auto_hammer") {
    override fun acceptsInput(stack: ItemStack): Boolean = crushingRecipe(stack, true) != null

    override fun acceptsTool(stack: ItemStack): Boolean = stack.item is Hammer

    override fun findRecipe(input: ItemStack, tool: ItemStack): CrushingRecipe? {
        val hammer = tool.item as? Hammer ?: return null
        return crushingRecipe(input, hammer.compressed)
    }

    override fun roll(recipe: CrushingRecipe, random: Random, fortune: Int): List<ItemStack> =
        recipe.roll(random, fortune)

    private fun crushingRecipe(stack: ItemStack, compressed: Boolean): CrushingRecipe? =
        Malleus.crushingRecipe(Block.getBlockFromItem(stack.item), stack.itemDamage, compressed)
}
