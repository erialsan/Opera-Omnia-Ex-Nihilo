package ooen

import blusunrize.immersiveengineering.api.crafting.CrusherRecipe as EngineeringCrusherRecipe
import cofh.thermalexpansion.ThermalExpansion
import cofh.thermalexpansion.util.crafting.PulverizerManager
import cpw.mods.fml.common.DummyModContainer
import cpw.mods.fml.common.Loader
import cpw.mods.fml.common.ModMetadata
import cpw.mods.fml.common.registry.GameRegistry
import crazypants.enderio.machine.crusher.CrusherRecipeManager
import ic2.api.recipe.RecipeInputItemStack
import ic2.api.recipe.Recipes
import ic2.core.BasicMachineRecipeManager
import java.io.File
import java.nio.file.Files
import mekanism.common.recipe.RecipeHandler
import mekanism.common.recipe.inputs.ItemStackInput
import mekanism.common.recipe.machines.CrusherRecipe as MekanismCrusherRecipe
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.common.config.Configuration
import ooen.nexus.registerMachineCrushingRecipes

internal fun checkMachineCrushing() {
    val ids = listOf("IC2", "ThermalExpansion", "EnderIO", "Mekanism", "ImmersiveEngineering")
    val modsField = Loader::class.java.getDeclaredField("namedMods").apply { isAccessible = true }
    val loader = Loader.instance()
    val previous = modsField.get(loader)
    modsField.set(
        loader,
        ids.associateWith { id -> DummyModContainer(ModMetadata().apply { modId = id }) },
    )
    try {
        verifyMachineCrushing()
    } finally {
        modsField.set(loader, previous)
    }
}

private fun verifyMachineCrushing() {
    val tempDir = Files.createTempDirectory("ooen-pulverizer-test").toFile()
    try {
        val ic2 = BasicMachineRecipeManager()
        Recipes.macerator = ic2
        ThermalExpansion.config.setConfiguration(
            Configuration(File(tempDir, "test-pulverizer.cfg"))
        )
        val sagMill = CrusherRecipeManager.getInstance()
        val cobble = ItemStack(Blocks.cobblestone)
        val sand = ItemStack(Blocks.sand)
        ic2.addRecipe(RecipeInputItemStack(cobble), null, sand.copy())
        PulverizerManager.addRecipe(3200, cobble.copy(), sand.copy())
        sagMill.addRecipe(cobble.copy(), 3200, sand.copy())
        RecipeHandler.addCrusherRecipe(cobble.copy(), sand.copy())
        EngineeringCrusherRecipe.addRecipe(sand.copy(), cobble.copy(), 3200)

        fun outputs(input: ItemStack): List<Item?> =
            listOf(
                ic2.getOutputFor(input, false)?.items?.single()?.item,
                PulverizerManager.getRecipe(input)?.primaryOutput?.item,
                sagMill.getRecipeForInput(input)?.outputs?.single()?.output?.item,
                (RecipeHandler.Recipe.CRUSHER.get()[ItemStackInput(input)]
                        as? MekanismCrusherRecipe)
                    ?.output
                    ?.output
                    ?.item,
                EngineeringCrusherRecipe.findRecipe(input)?.output?.item,
            )

        registerMachineCrushingRecipes(replace = false)
        check(outputs(cobble).all { it === sand.item })
        val dust = Item.getItemFromBlock(GameRegistry.findBlock("ooen_malleus", "dust"))
        check(outputs(sand).all { it === dust })

        registerMachineCrushingRecipes(replace = true)
        check(outputs(cobble).all { it === Item.getItemFromBlock(Blocks.gravel) })
        val endGravel =
            Item.getItemFromBlock(GameRegistry.findBlock("ooen_malleus", "crushed_end_stone"))
        check(outputs(ItemStack(Blocks.end_stone)).all { it === endGravel })
    } finally {
        tempDir.deleteRecursively()
    }
}
