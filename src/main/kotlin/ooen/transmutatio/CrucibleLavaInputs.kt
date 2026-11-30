package ooen.transmutatio

import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.BundledJson

internal object CrucibleLavaInputs {
    private const val RESOURCE = "/ooen/transmutatio/crucible_lava_inputs.json"

    private data class Input(val item: Item?, val metadata: Int, val ore: String?, val amount: Int)

    private lateinit var inputs: List<Input>

    fun load() {
        inputs =
            BundledJson.readArray(RESOURCE).map { element ->
                val row = element.asJsonObject
                val amount = row.get("millibuckets").asBigDecimal.intValueExact()
                require(amount in 1..CRUCIBLE_CAPACITY) {
                    "$RESOURCE: invalid millibuckets $amount"
                }
                val id = row.get("item")?.asString
                val item = id?.let { Item.itemRegistry.getObject(it) as? Item }
                require(id == null || item != null) { "$RESOURCE: unknown item $id" }
                val ore = row.get("ore")?.asString
                require(item != null || ore != null) { "$RESOURCE: missing item or ore" }
                val metadata = row.get("metadata")?.asBigDecimal?.intValueExact() ?: 0
                require(metadata in 0..<OreDictionary.WILDCARD_VALUE) {
                    "$RESOURCE: invalid metadata $metadata"
                }
                Input(item, metadata, ore, amount)
            }
    }

    fun volume(stack: ItemStack): Int {
        inputs
            .firstOrNull { it.item === stack.item && it.metadata == stack.itemDamage }
            ?.let {
                return it.amount
            }
        val ores = OreDictionary.getOreIDs(stack).map(OreDictionary::getOreName)
        return inputs.firstOrNull { it.ore in ores }?.amount ?: 0
    }
}
