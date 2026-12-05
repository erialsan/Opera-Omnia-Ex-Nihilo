package ooen.industria

import java.util.Random
import net.minecraft.block.Block
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.item.ItemStack
import ooen.malleus.CrushingRecipe
import ooen.malleus.CrushingRecipes
import ooen.malleus.Hammer
import ooen.malleus.PoweredHammer

internal class AutoHammerTile :
    AutoMachineTile<CrushingRecipe>("auto_hammer", SieveUpgrade.entries) {
    override fun acceptsInput(stack: ItemStack): Boolean = crushingRecipe(stack, true) != null

    override fun acceptsTool(stack: ItemStack): Boolean =
        stack.item is Hammer || (stack.item as? PoweredHammer)?.usableInMachines == true

    override fun findRecipe(
        input: ItemStack,
        tool: ItemStack?,
    ): CrushingRecipe? {
        if (tool == null || !acceptsTool(tool)) return null
        return crushingRecipe(input, (tool.item as? Hammer)?.compressed == true)
    }

    override fun roll(
        recipe: CrushingRecipe,
        random: Random,
        tool: ItemStack?,
    ): List<ItemStack> {
        val fortune =
            EnchantmentHelper.getEnchantmentLevel(Enchantment.fortune.effectId, tool) +
                upgradeLevel(SieveUpgrade.FORTUNE)
        return recipe.roll(random, fortune)
    }

    private fun crushingRecipe(
        stack: ItemStack,
        compressed: Boolean,
    ): CrushingRecipe? =
        CrushingRecipes.find(Block.getBlockFromItem(stack.item), stack.itemDamage, compressed)
}
