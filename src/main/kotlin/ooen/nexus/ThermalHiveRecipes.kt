package ooen.nexus

import cpw.mods.fml.common.event.FMLInterModComms
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.fluids.FluidRegistry
import ooen.BundledJson

private const val THERMAL_EXPANSION = "ThermalExpansion"
private const val HIVE_RECIPE_ENERGY = 10_000
private const val SMELTER_MATERIAL_COUNT = 8
private const val TRANSPOSER_FLUID_AMOUNT = 8_000

internal fun registerThermalHiveRecipes(scented: Block, forestryHive: Block) {
    val extraHive = GameRegistry.findBlock("ExtraBees", "hive")
    for (element in BundledJson.readArray("/ooen/nexus/thermal_hives.json")) {
        val row = element.asJsonObject
        val variant = row.get("variant").asInt
        val material = row.get("material")?.asString
        if (material != null) {
            val ingredient = Item.itemRegistry.getObject(material) as? Item ?: continue
            val recipe =
                NBTTagCompound().apply {
                    setInteger("energy", HIVE_RECIPE_ENERGY)
                    setTag("primaryInput", ItemStack(scented).writeToNBT(NBTTagCompound()))
                    setTag(
                        "secondaryInput",
                        ItemStack(ingredient, SMELTER_MATERIAL_COUNT).writeToNBT(NBTTagCompound()),
                    )
                    setTag(
                        "primaryOutput",
                        ItemStack(forestryHive, 1, variant).writeToNBT(NBTTagCompound()),
                    )
                }
            FMLInterModComms.sendMessage(THERMAL_EXPANSION, "SmelterRecipe", recipe)
        } else if (extraHive != null) {
            val fluid =
                FluidRegistry.getFluidStack(row.get("fluid").asString, TRANSPOSER_FLUID_AMOUNT)
                    ?: continue
            val recipe =
                NBTTagCompound().apply {
                    setInteger("energy", HIVE_RECIPE_ENERGY)
                    setTag("input", ItemStack(scented).writeToNBT(NBTTagCompound()))
                    setTag("output", ItemStack(extraHive, 1, variant).writeToNBT(NBTTagCompound()))
                    setTag("fluid", fluid.writeToNBT(NBTTagCompound()))
                    setBoolean("reversible", false)
                }
            FMLInterModComms.sendMessage(THERMAL_EXPANSION, "TransposerFillRecipe", recipe)
        }
    }
}
