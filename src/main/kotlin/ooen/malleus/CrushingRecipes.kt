package ooen.malleus

import net.minecraft.block.Block
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.BundledJson
import ooen.compressio.CompressedBlocks
import ooen.concreteOreStacks

internal object CrushingRecipes {
    private const val RESOURCE = "/ooen/malleus/crushing_recipes.json"
    private val recipeResources = mutableListOf(RESOURCE)

    private class Recipe(
        val input: Block,
        val metadata: Int?,
        val output: ItemStack,
        val compressed: Boolean,
    )

    private var byInput = emptyMap<Block, List<Recipe>>()
    private var compressible = emptyList<Recipe>()

    fun addRecipeResource(path: String) {
        recipeResources.add(path)
    }

    fun load() {
        val recipes = recipeResources.flatMap(::readRecipes)
        byInput = recipes.groupBy { it.input }
        compressible = recipes.filter { it.compressed }
    }

    private fun readRecipes(path: String) =
        BundledJson.readArray(path).mapIndexedNotNull { index, element ->
            val row = element.asJsonObject
            val inputId = row.get("input").asString
            val outputId = row.get("output")?.asString
            val ore = row.get("ore")?.asString
            require((outputId == null) != (ore == null)) {
                "$path, entry ${index + 1}: specify one output item or ore key"
            }
            val input = findBlock(inputId)
            if (input == null) {
                require(row.get("optional")?.asBoolean == true) {
                    "$path, entry ${index + 1}: unknown input block $inputId"
                }
                return@mapIndexedNotNull null
            }
            val metadata = row.get("inputMetadata")?.asBigDecimal?.intValueExact()
            require(metadata == null || metadata in 0..15) {
                "$path, entry ${index + 1}: invalid inputMetadata for $inputId"
            }
            val compressed = row.get("compressed")?.asBoolean == true
            require(!compressed || metadata == null) {
                "$path, entry ${index + 1}: compressed recipes match the base block"
            }
            val outputMetadata = row.get("outputMetadata")?.asBigDecimal?.intValueExact()
            require(
                outputMetadata == null ||
                    (outputId != null && outputMetadata in 0..<OreDictionary.WILDCARD_VALUE)
            ) {
                "$path, entry ${index + 1}: invalid outputMetadata for $outputId"
            }
            val output =
                if (ore != null) {
                    concreteOreStacks(ore).firstOrNull()?.copy()?.apply { stackSize = 1 }
                } else {
                    val item = Item.itemRegistry.getObject(outputId) as? Item
                    require(item != null || row.get("optional")?.asBoolean == true) {
                        "$path, entry ${index + 1}: unknown output item $outputId"
                    }
                    item?.let { ItemStack(it, 1, outputMetadata ?: 0) }
                }
            output?.let { Recipe(input, metadata, it, compressed) }
        }

    fun output(
        input: Block,
        metadata: Int?,
    ): ItemStack? =
        byInput[input]
            ?.firstOrNull { metadata == null || it.metadata == null || it.metadata == metadata }
            ?.output
            ?.copy()

    fun compressedOutput(
        input: Block,
        metadata: Int?,
    ): ItemStack? =
        compressible
            .firstOrNull { CompressedBlocks.hasVariant(it.input, input, metadata) }
            ?.output
            ?.copy()

    private fun findBlock(id: String): Block? =
        if (Block.blockRegistry.containsKey(id)) {
            Block.blockRegistry.getObject(id) as? Block
        } else {
            null
        }
}
