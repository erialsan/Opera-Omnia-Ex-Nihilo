package ooen.industria

import java.util.*
import net.minecraft.block.Block
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.item.ItemStack
import ooen.malleus.CrushingRecipe
import ooen.malleus.CrushingRecipes
import ooen.malleus.Hammer
import ooen.malleus.PoweredHammer

internal class AutoHammerTile :
    AutoMachineTile<CrushingRecipe>(
        MachineSpec(
            id = "auto_hammer",
            upgrades = SieveUpgrade.entries,
            toolMode =
                ToolMode.Required(
                    slotKey = "ooen.machine.hammer_slot",
                    missingKey = "ooen.machine.status.no_hammer",
                ),
        )
    ) {
    private fun supportsCompressed(tool: ItemStack?): Boolean =
        (tool?.item as? Hammer)?.compressed == true || upgradeLevel(SieveUpgrade.COMPRESSION) > 0

    override fun acceptsInput(stack: ItemStack): Boolean =
        crushingRecipe(stack, supportsCompressed(getStackInSlot(TOOL_SLOT))) != null

    override fun acceptsTool(stack: ItemStack): Boolean =
        stack.item is Hammer || (stack.item as? PoweredHammer)?.usableInMachines == true

    override fun findRecipe(
        input: ItemStack,
        tool: ItemStack?,
    ): CrushingRecipe? {
        if (tool == null || !acceptsTool(tool)) return null
        return crushingRecipe(input, supportsCompressed(tool))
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
