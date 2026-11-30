package ooen.malleus

import net.minecraft.block.Block
import net.minecraft.item.Item
import ooen.BundledJson
import ooen.compressio.CompressedBlocks

internal object CrushingRecipes {
    private const val RESOURCE = "/ooen/malleus/crushing_recipes.json"

    private class Recipe(
        val input: Block,
        val metadata: Int?,
        val output: Block,
        val compressed: Boolean,
    )

    private var byInput = emptyMap<Block, List<Recipe>>()
    private var compressible = emptyList<Recipe>()

    fun load() {
        val recipes =
            BundledJson.readArray(RESOURCE).mapIndexedNotNull { index, element ->
                val row = element.asJsonObject
                val inputId = row.get("input").asString
                val outputId = row.get("output").asString
                val input = findBlock(inputId)
                val output = findBlock(outputId)?.takeIf { Item.getItemFromBlock(it) != null }
                if (input == null || output == null) {
                    require(row.get("optional")?.asBoolean == true) {
                        "$RESOURCE, entry ${index + 1}: unknown input or output: $inputId -> $outputId"
                    }
                    return@mapIndexedNotNull null
                }
                val metadata = row.get("inputMetadata")?.asBigDecimal?.intValueExact()
                require(metadata == null || metadata in 0..15) {
                    "$RESOURCE, entry ${index + 1}: invalid inputMetadata for $inputId"
                }
                val compressed = row.get("compressed")?.asBoolean == true
                require(!compressed || metadata == null) {
                    "$RESOURCE, entry ${index + 1}: compressed recipes match the base block"
                }
                Recipe(input, metadata, output, compressed)
            }
        byInput = recipes.groupBy { it.input }
        compressible = recipes.filter { it.compressed }
    }

    fun output(input: Block, metadata: Int?): Block? =
        byInput[input]
            ?.firstOrNull { metadata == null || it.metadata == null || it.metadata == metadata }
            ?.output

    fun compressedOutput(input: Block, metadata: Int?): Block? =
        compressible.firstOrNull { CompressedBlocks.hasVariant(it.input, input, metadata) }?.output

    private fun findBlock(id: String): Block? =
        if (Block.blockRegistry.containsKey(id)) Block.blockRegistry.getObject(id) as? Block
        else null
}
