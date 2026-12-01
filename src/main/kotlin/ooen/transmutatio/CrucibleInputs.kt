package ooen.transmutatio

import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.oredict.OreDictionary
import ooen.BundledJson
import ooen.materia.MetalForm

internal object CrucibleInputs {
    private const val LAVA = "/ooen/transmutatio/crucible_lava_inputs.json"
    private const val METALS = "/ooen/transmutatio/crucible_metal_inputs.json"

    private data class Input(
        val item: Item?,
        val metadata: Int,
        val ore: String?,
        val fluid: Fluid,
        val amount: Int,
    )

    private lateinit var inputs: List<Input>

    fun load() {
        val lava =
            BundledJson.readArray(LAVA).map { element ->
                val row = element.asJsonObject
                val amount = row.get("millibuckets").asBigDecimal.intValueExact()
                require(amount in 1..CRUCIBLE_CAPACITY) {
                    "$LAVA: invalid millibuckets $amount"
                }
                val id = row.get("item")?.asString
                val item = id?.let { Item.itemRegistry.getObject(it) as? Item }
                require(id == null || item != null) { "$LAVA: unknown item $id" }
                val ore = row.get("ore")?.asString
                require(item != null || ore != null) { "$LAVA: missing item or ore" }
                val metadata = row.get("metadata")?.asBigDecimal?.intValueExact() ?: 0
                require(metadata in 0..<OreDictionary.WILDCARD_VALUE) {
                    "$LAVA: invalid metadata $metadata"
                }
                Input(item, metadata, ore, FluidRegistry.LAVA, amount)
            }
        val metals =
            BundledJson.readArray(METALS).mapNotNull { element ->
                val row = element.asJsonObject
                val metal = row.get("metal").asString
                val amount = row.get("millibuckets").asBigDecimal.intValueExact()
                require(amount in 1..CRUCIBLE_CAPACITY) { "$METALS: invalid millibuckets $amount" }
                val fluid =
                    row.getAsJsonArray("fluids").firstNotNullOfOrNull {
                        FluidRegistry.getFluid(it.asString)
                    } ?: return@mapNotNull null
                Input(null, 0, MetalForm.POWDER.oreKey(metal), fluid, amount)
            }
        inputs = lava + metals
    }

    fun output(stack: ItemStack): FluidStack? {
        inputs
            .firstOrNull { it.item === stack.item && it.metadata == stack.itemDamage }
            ?.let {
                return FluidStack(it.fluid, it.amount)
            }
        val ores = OreDictionary.getOreIDs(stack).map(OreDictionary::getOreName)
        return inputs.firstOrNull { it.ore in ores }?.let { FluidStack(it.fluid, it.amount) }
    }
}
