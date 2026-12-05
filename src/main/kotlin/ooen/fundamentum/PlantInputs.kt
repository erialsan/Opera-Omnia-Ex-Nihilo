package ooen.fundamentum

import com.gtnewhorizon.gtnhlib.util.ItemUtil
import com.gtnewhorizon.gtnhlib.util.data.ItemId
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.BundledJson

internal object PlantInputs {
    private const val RESOURCE = "/ooen/fundamentum/plant_inputs.json"
    private val recipeResources = mutableListOf(RESOURCE)
    private val items = mutableMapOf<Item, MutableSet<Int>>()
    private val ores = mutableSetOf<String>()

    fun addRecipeResource(path: String) {
        recipeResources.add(path)
    }

    fun load() {
        items.clear()
        ores.clear()
        recipeResources.forEach(::readInputs)
    }

    private fun readInputs(path: String) {
        for (element in BundledJson.readArray(path)) {
            val row = element.asJsonObject
            require(row.has("item") != row.has("ore")) { "$path: specify one item or ore" }
            if (row.has("item")) {
                val id = row.get("item").asString
                val item = Item.itemRegistry.getObject(id) as? Item
                if (item == null && row.get("optional")?.asBoolean == true) continue
                requireNotNull(item) { "$path: unknown item $id" }
                val metadata = row.get("metadata")?.asBigDecimal?.intValueExact()
                require(metadata == null || metadata in 0..<OreDictionary.WILDCARD_VALUE) {
                    "$path: invalid metadata $metadata for $id"
                }
                items
                    .getOrPut(item) { mutableSetOf() }
                    .add(metadata ?: OreDictionary.WILDCARD_VALUE)
            } else {
                require(!row.has("metadata")) { "$path: metadata is only valid with item" }
                ores.add(row.get("ore").asString)
            }
        }
    }

    fun accepts(stack: ItemStack): Boolean {
        val metadata = items[stack.item]
        return metadata?.contains(OreDictionary.WILDCARD_VALUE) == true ||
            metadata?.contains(stack.itemDamage) == true ||
            OreDictionary.getOreIDs(stack).any { OreDictionary.getOreName(it) in ores }
    }

    fun acceptsCompost(stack: ItemStack): Boolean = stack.item === Ash || accepts(stack)

    fun compostStacks(): List<ItemStack> = stacks() + ItemStack(Ash)

    fun stacks(): List<ItemStack> =
        (items.asSequence().flatMap { (item, metadata) ->
                metadata.map { ItemStack(item, 1, it) }
            } + ores.asSequence().flatMap { OreDictionary.getOres(it, false) })
            .filterNot(ItemUtil::isStackEmpty)
            .distinctBy { ItemId.createNoCopy(it.item, it.itemDamage, it.tagCompound) }
            .mapNotNull { ItemUtil.copyAmount(1, it) }
            .toList()
}
