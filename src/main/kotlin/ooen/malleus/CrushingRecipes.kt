package ooen.malleus

import com.google.gson.JsonObject
import java.util.*
import net.minecraft.block.Block
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.compressio.COMPRESSION_AMOUNT
import ooen.compressio.CompressedBlocks
import ooen.core.BundledJson
import ooen.core.addStackCopies
import ooen.core.concreteOreStacks
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm
import ooen.materia.OreBlock
import ooen.tool.fortuneMultiplier

private val BASE_ORE_FRAGMENTS: Int
    get() = MalleusConfig.baseOreFragments
private val BASE_SAWDUST: Int
    get() = MalleusConfig.baseSawdust
private const val SAWDUST_VARIATION = 3

internal object CrushingRecipes {
    private const val RESOURCE = "/ooen/malleus/crushing_recipes.json"
    private val recipeResources = mutableListOf(RESOURCE)

    private class Recipe(
        val input: Block,
        val metadata: Int?,
        val output: CrushingDrop,
        val compressed: Boolean,
        val additional: Boolean,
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
            val output = crushingOutput(row, "$path, entry ${index + 1}")
            val additional = row.get("additional")?.asBoolean == true
            require(!additional || !compressed) { "$path: only normal recipes can add drops" }
            output?.let { Recipe(input, metadata, it, compressed, additional) }
        }

    fun output(
        input: Block,
        metadata: Int?,
    ): ItemStack? = matchingOutputs(input, metadata).firstOrNull()?.stack?.copy()

    private fun matchingOutputs(
        input: Block,
        metadata: Int?,
    ): List<CrushingDrop> {
        val matching =
            byInput[input].orEmpty().filter {
                metadata == null || it.metadata == null || it.metadata == metadata
            }
        return listOfNotNull(matching.firstOrNull { !it.additional }?.output) +
            matching.filter { it.additional }.map { it.output }
    }

    fun compressedOutput(
        input: Block,
        metadata: Int?,
    ): ItemStack? =
        compressible
            .firstOrNull { CompressedBlocks.hasVariant(it.input, it.metadata, input, metadata) }
            ?.output
            ?.stack
            ?.copy()

    fun find(
        block: Block,
        metadata: Int,
        compressed: Boolean,
    ): CrushingRecipe? {
        val compressedDrop = if (compressed) compressedOutput(block, metadata) else null
        return when {
            compressedDrop != null -> {
                CrushingRecipe(compressedDrop, CrushingRecipe.Kind.COMPRESSED)
            }

            block is OreBlock -> {
                crushedOreForm(block.form(metadata))
                    ?.let { MetalCatalog.candidates(block.metal, it).firstOrNull() }
                    ?.let { CrushingRecipe(it, CrushingRecipe.Kind.ORE) }
            }

            else -> {
                val drops = matchingOutputs(block, metadata)
                val primary = drops.firstOrNull() ?: return woodRecipe(block, metadata)
                CrushingRecipe(primary.stack, CrushingRecipe.Kind.NORMAL, drops.drop(1))
            }
        }
    }

    fun canCrush(
        block: Block,
        compressed: Boolean,
        metadata: Int? = null,
    ): Boolean {
        val normal = output(block, metadata) != null || Sawdust.isLog(block, metadata)
        return normal ||
            canCrushOre(block, metadata) ||
            (compressed && compressedOutput(block, metadata) != null)
    }

    fun canCrushOre(
        block: Block,
        metadata: Int? = null,
    ): Boolean =
        block is OreBlock && (metadata == null || crushedOreForm(block.form(metadata)) != null)

    private fun crushedOreForm(form: MetalForm?): MetalForm? =
        when (form) {
            MetalForm.GRAVEL -> MetalForm.SMALL_SAND
            MetalForm.SAND -> MetalForm.SMALL_POWDER
            else -> null
        }
}

private fun findBlock(id: String): Block? =
    if (Block.blockRegistry.containsKey(id)) Block.blockRegistry.getObject(id) as? Block else null

internal class CrushingDrop(
    val stack: ItemStack,
    private val chance: Float,
    private val fortuneChance: Float,
) {
    fun rolls(
        random: Random,
        fortune: Int,
    ): Boolean =
        chance >= 1f || random.nextFloat() < chance + fortuneChance * fortune.coerceAtLeast(0)
}

private fun crushingOutput(
    row: JsonObject,
    location: String,
): CrushingDrop? =
    crushingOutputStack(row, location)?.let { stack ->
        val chance = row.get("chance")?.asFloat ?: 1f
        val fortuneChance = row.get("fortuneChance")?.asFloat ?: 0f
        require(chance in 0f..1f && fortuneChance.isFinite() && fortuneChance >= 0f) {
            "$location: invalid drop probability"
        }
        require((chance == 1f && fortuneChance == 0f) || row.get("additional")?.asBoolean == true) {
            "$location: only additional drops can use a probability"
        }
        CrushingDrop(stack, chance, fortuneChance)
    }

private fun crushingOutputStack(
    row: JsonObject,
    location: String,
): ItemStack? {
    val outputId = row.get("output")?.asString
    val ore = row.get("ore")?.asString
    require((outputId == null) != (ore == null)) { "$location: specify one output item or ore key" }
    val metadata = row.get("outputMetadata")?.asBigDecimal?.intValueExact()
    require(
        metadata == null || (outputId != null && metadata in 0..<OreDictionary.WILDCARD_VALUE)
    ) {
        "$location: invalid outputMetadata for $outputId"
    }
    val quantity = row.get("quantity")?.asBigDecimal?.intValueExact() ?: 1
    require(quantity in 1..64) { "$location: invalid output quantity" }
    if (ore != null) {
        return concreteOreStacks(ore).firstOrNull()?.copy()?.apply { stackSize = quantity }
    }
    val item = Item.itemRegistry.getObject(outputId) as? Item
    require(item != null || row.get("optional")?.asBoolean == true) {
        "$location: unknown output item $outputId"
    }
    return item?.let { ItemStack(it, quantity, metadata ?: 0) }
}

private fun woodRecipe(
    block: Block,
    metadata: Int,
): CrushingRecipe? =
    if (Sawdust.isLog(block, metadata)) {
        CrushingRecipe(ItemStack(Sawdust), CrushingRecipe.Kind.SAWDUST)
    } else {
        null
    }

internal class CrushingRecipe(
    private val output: ItemStack,
    val kind: Kind,
    private val additionalOutputs: List<CrushingDrop> = emptyList(),
) {
    enum class Kind {
        NORMAL,
        COMPRESSED,
        ORE,
        SAWDUST,
    }

    fun roll(
        random: Random,
        fortune: Int,
    ): List<ItemStack> {
        val quantity =
            when (kind) {
                Kind.NORMAL -> {
                    output.stackSize
                }

                Kind.COMPRESSED -> {
                    COMPRESSION_AMOUNT
                }

                Kind.ORE -> {
                    (BASE_ORE_FRAGMENTS + random.nextInt(2)) * fortuneMultiplier(random, fortune)
                }

                Kind.SAWDUST -> {
                    BASE_SAWDUST +
                        random.nextInt(SAWDUST_VARIATION) +
                        random.nextInt(fortune.coerceAtLeast(0) + 1)
                }
            }
        return buildList {
            addStackCopies(output, quantity)
            for (drop in additionalOutputs) {
                if (drop.rolls(random, fortune)) addStackCopies(drop.stack, drop.stack.stackSize)
            }
        }
    }
}
