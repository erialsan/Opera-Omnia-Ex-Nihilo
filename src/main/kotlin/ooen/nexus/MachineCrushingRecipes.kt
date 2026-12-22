package ooen.nexus

import blusunrize.immersiveengineering.api.crafting.CrusherRecipe as EngineeringCrusherRecipe
import cofh.thermalexpansion.util.crafting.PulverizerManager
import com.google.gson.stream.JsonReader
import cpw.mods.fml.common.Loader
import crazypants.enderio.machine.crusher.CrusherRecipeManager
import ic2.api.recipe.RecipeInputItemStack
import ic2.api.recipe.Recipes
import mekanism.common.recipe.RecipeHandler
import net.minecraft.block.Block
import net.minecraft.item.ItemStack
import ooen.core.data.DataDirectory
import ooen.core.data.EntryHeader
import ooen.core.data.RefResolver
import ooen.core.data.StagedRegistry
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextIntExact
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

private fun machineCrushingRecipes(): List<MachineCrushingRecipe> {
    val staged = StagedRegistry<MachineCrushingRecipe>()
    for (source in
        DataDirectory.directorySources(
            "registries/machine_crushing",
            listOf("/ooen/nexus/machine_crushing.json"),
        )) {
        StreamingJson.forEachObjectInArray(source) { _, reader ->
            val row = MachineCrushingRow().also { it.read(reader) }
            if (row.header.disabled) {
                staged.disable(row.header.id)
            } else if (row.header.shouldLoad()) {
                staged.put(row.header.id, row.toRecipe())
            }
        }
    }
    return staged.activeValues()
}

private class MachineCrushingRow {
    val header = EntryHeader()
    var inputRef: String? = null
    var bonusRef: String? = null
    var bonusOre: String? = null
    var bonusChance = 0

    fun read(reader: JsonReader) {
        while (reader.hasNext()) {
            val name = reader.nextName()
            if (header.tryReadField(name, reader)) continue
            when (name) {
                "input" -> inputRef = reader.nextString()
                "thermalBonus" -> bonusRef = reader.nextString()
                "thermalBonusOre" -> bonusOre = reader.nextString()
                "bonusChance" -> bonusChance = reader.nextIntExact()
                else -> reader.skipValue()
            }
        }
    }

    fun toRecipe(): MachineCrushingRecipe {
        val rawInput = requireNotNull(inputRef) { "Missing field: input" }
        val block =
            requireNotNull(Block.getBlockFromName(rawInput)) {
                "Unknown crushing input $rawInput"
            }
        val output =
            requireNotNull(CrushingRecipes.output(block, 0)) { "No hammer recipe for $rawInput" }
        val bonus =
            bonusRef?.let { ref ->
                requireNotNull(RefResolver.resolveItem(ref)) { "Unknown pulverizer bonus $ref" }
                    .toItemStack(1)
            } ?: bonusOre?.let { RefResolver.resolveItem("ore:$it")?.toItemStack(1) }
        return MachineCrushingRecipe(ItemStack(block), output, bonus, bonusChance)
    }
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
