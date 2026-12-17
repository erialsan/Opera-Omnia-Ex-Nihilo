package ooen.nexus

import blusunrize.immersiveengineering.api.crafting.CrusherRecipe as EngineeringCrusherRecipe
import cofh.thermalexpansion.util.crafting.PulverizerManager
import cpw.mods.fml.common.Loader
import crazypants.enderio.machine.crusher.CrusherRecipeManager
import ic2.api.recipe.RecipeInputItemStack
import ic2.api.recipe.Recipes
import mekanism.common.recipe.RecipeHandler
import net.minecraft.block.Block
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import ooen.core.BundledJson
import ooen.core.concreteOreStacks
import ooen.malleus.CrushingRecipes

private const val CRUSHING_ENERGY = 3200

private data class MachineCrushingRecipe(
    val input: ItemStack,
    val output: ItemStack,
    val thermalBonus: ItemStack?,
    val thermalBonusChance: Int,
)

internal fun registerMachineCrushingRecipes(replace: Boolean) {
    val registrars =
        buildList<(MachineCrushingRecipe, Boolean) -> Unit> {
            if (Loader.isModLoaded("IC2")) add(::registerMaceratorRecipe)
            if (Loader.isModLoaded("ThermalExpansion")) add(::registerPulverizerRecipe)
            if (Loader.isModLoaded("EnderIO")) add(::registerSagMillRecipe)
            if (Loader.isModLoaded("Mekanism")) add(::registerMekanismCrusherRecipe)
            if (Loader.isModLoaded("ImmersiveEngineering")) add(::registerEngineeringCrusherRecipe)
        }
    if (registrars.isEmpty()) return
    for (recipe in machineCrushingRecipes()) {
        registrars.forEach { it(recipe, replace) }
    }
}

private fun machineCrushingRecipes(): List<MachineCrushingRecipe> =
    BundledJson.readArray("/ooen/nexus/machine_crushing.json").map { element ->
        val row = element.asJsonObject
        val id = row.get("input").asString
        val block = requireNotNull(Block.getBlockFromName(id)) { "Unknown crushing input $id" }
        val output = requireNotNull(CrushingRecipes.output(block, 0)) { "No hammer recipe for $id" }
        val bonus =
            row.get("thermalBonus")?.asString?.let { bonusId ->
                val item = Item.itemRegistry.getObject(bonusId) as? Item
                ItemStack(requireNotNull(item) { "Unknown pulverizer bonus $bonusId" })
            } ?: row.get("thermalBonusOre")?.asString?.let { concreteOreStacks(it).firstOrNull() }
        MachineCrushingRecipe(
            ItemStack(block),
            output,
            bonus?.copy()?.apply { stackSize = 1 },
            row.get("bonusChance")?.asInt ?: 0,
        )
    }

private fun registerMaceratorRecipe(
    recipe: MachineCrushingRecipe,
    replace: Boolean,
) {
    val manager = Recipes.macerator ?: return
    val existing = manager.recipes.keys.filter { it.matches(recipe.input) }
    if (existing.isNotEmpty() && !replace) return
    existing.forEach(manager.recipes::remove)
    manager.addRecipe(RecipeInputItemStack(recipe.input.copy()), null, recipe.output.copy())
}

private fun registerPulverizerRecipe(
    recipe: MachineCrushingRecipe,
    replace: Boolean,
) {
    if (PulverizerManager.recipeExists(recipe.input)) {
        if (!replace || !PulverizerManager.removeRecipe(recipe.input)) return
    }
    PulverizerManager.addRecipe(
        CRUSHING_ENERGY,
        recipe.input.copy(),
        recipe.output.copy(),
        recipe.thermalBonus?.copy(),
        recipe.thermalBonusChance,
    )
}

private fun registerSagMillRecipe(
    recipe: MachineCrushingRecipe,
    replace: Boolean,
) {
    val manager = CrusherRecipeManager.getInstance()
    val existing = manager.getRecipeForInput(recipe.input)
    if (existing != null && (!replace || !manager.recipes.removeIf { it === existing })) return
    manager.addRecipe(recipe.input.copy(), CRUSHING_ENERGY, recipe.output.copy())
}

private fun registerMekanismCrusherRecipe(
    recipe: MachineCrushingRecipe,
    replace: Boolean,
) {
    if (!replace && RecipeHandler.Recipe.CRUSHER.containsRecipe(recipe.input)) return
    RecipeHandler.addCrusherRecipe(recipe.input.copy(), recipe.output.copy())
}

private fun registerEngineeringCrusherRecipe(
    recipe: MachineCrushingRecipe,
    replace: Boolean,
) {
    val existing = EngineeringCrusherRecipe.findRecipe(recipe.input)
    if (existing != null) {
        if (!replace) return
        EngineeringCrusherRecipe.recipeList.remove(existing)
    }
    EngineeringCrusherRecipe.addRecipe(recipe.output.copy(), recipe.input.copy(), CRUSHING_ENERGY)
}
