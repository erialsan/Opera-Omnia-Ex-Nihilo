package ooen.nexus

import cofh.thermalexpansion.util.crafting.SmelterManager
import cofh.thermalexpansion.util.crafting.TransposerManager
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.FluidRegistry
import ooen.core.data.DataDirectory
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextIntExact

private const val HIVE_RECIPE_ENERGY = 10_000
private const val SMELTER_MATERIAL_COUNT = 8
private const val TRANSPOSER_FLUID_AMOUNT = 8_000

internal fun registerThermalHiveRecipes() {
    val scented = GameRegistry.findBlock("ooen_nexus", "scented_hive") ?: return
    val forestryHive = GameRegistry.findBlock("Forestry", "beehives") ?: return
    val extraHive = GameRegistry.findBlock("ExtraBees", "hive")
    StreamingJson.forEachObjectInArray(
        DataDirectory.bundledResource("/ooen/nexus/thermal_hives.json"),
        strictOverride = true,
    ) { _, reader ->
        var variant = 0
        var material: String? = null
        var fluidName: String? = null
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "variant" -> variant = reader.nextIntExact()
                "material" -> material = reader.nextString()
                "fluid" -> fluidName = reader.nextString()
                else -> reader.skipValue()
            }
        }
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
        } else if (extraHive != null && fluidName != null) {
            val fluid =
                FluidRegistry.getFluidStack(fluidName, TRANSPOSER_FLUID_AMOUNT)
                    ?: return@forEachObjectInArray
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
