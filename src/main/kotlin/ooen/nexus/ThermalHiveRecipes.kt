package ooen.nexus

import cofh.thermalexpansion.util.crafting.SmelterManager
import cofh.thermalexpansion.util.crafting.TransposerManager
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.FluidRegistry
import ooen.core.BundledJson

private const val HIVE_RECIPE_ENERGY = 10_000
private const val SMELTER_MATERIAL_COUNT = 8
private const val TRANSPOSER_FLUID_AMOUNT = 8_000

internal fun registerThermalHiveRecipes() {
    val scented = GameRegistry.findBlock("ooen_nexus", "scented_hive") ?: return
    val forestryHive = GameRegistry.findBlock("Forestry", "beehives") ?: return
    val extraHive = GameRegistry.findBlock("ExtraBees", "hive")
    for (element in BundledJson.readArray("/ooen/nexus/thermal_hives.json")) {
        val row = element.asJsonObject
        val variant = row.get("variant").asInt
        val material = row.get("material")?.asString
        if (material != null) {
            val ingredient = Item.itemRegistry.getObject(material) as? Item
            if (ingredient != null) {
                SmelterManager.addRecipe(
                    HIVE_RECIPE_ENERGY,
                    ItemStack(scented),
                    ItemStack(ingredient, SMELTER_MATERIAL_COUNT),
                    ItemStack(forestryHive, 1, variant),
                )
            }
        } else if (extraHive != null) {
            val fluid =
                FluidRegistry.getFluidStack(row.get("fluid").asString, TRANSPOSER_FLUID_AMOUNT)
                    ?: continue
            TransposerManager.addFillRecipe(
                HIVE_RECIPE_ENERGY,
                ItemStack(scented),
                ItemStack(extraHive, 1, variant),
                fluid,
                false,
                false,
            )
        }
    }
}
