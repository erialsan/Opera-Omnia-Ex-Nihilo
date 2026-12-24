package ooen.malleus

import com.google.gson.stream.JsonReader
import java.util.IdentityHashMap
import java.util.Random
import net.minecraft.block.Block
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.core.addStackCopies
import ooen.core.data.CompactStack
import ooen.core.data.DataDirectory
import ooen.core.data.DataSource
import ooen.core.data.EntryHeader
import ooen.core.data.META_MASK_ALL
import ooen.core.data.RefResolver
import ooen.core.data.StagedRegistry
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextFloatFinite
import ooen.core.data.StreamingJson.nextIntExact
import ooen.core.data.firstMeta
import ooen.core.data.matchesMeta
import ooen.core.data.metaMask
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm
import ooen.materia.OreBlock
import ooen.tool.fortuneMultiplier

private val BASE_ORE_FRAGMENTS: Int
    get() = MalleusConfig.baseOreFragments
private val BASE_SAWDUST: Int
    get() = MalleusConfig.baseSawdust
private const val SAWDUST_VARIATION = 3
private const val COMPRESSION_AMOUNT = 9

internal object CrushingRecipes {
    internal var compressedVariantMatcher: (Block, Int?, Block, Int?) -> Boolean = { _, _, _, _ ->
        false
    }
    private const val RESOURCE = "/ooen/malleus/crushing_recipes.json"
    private val recipeResources = mutableListOf(RESOURCE)

    internal class Recipe(
        val input: Block,
        val metaMask: Short,
        val output: CrushingDrop,
        val compressed: Boolean,
        val additional: Boolean,
    ) {
        val explicitMetadata: Int?
            get() = if (metaMask == META_MASK_ALL) null else metaMask.firstMeta()
    }

    private var byInput = IdentityHashMap<Block, Array<Recipe>>()
    private var compressible = emptyArray<Recipe>()

    fun addRecipeResource(path: String) {
        if (path !in recipeResources) recipeResources.add(path)
    }

    fun load() {
        val staged = StagedRegistry<Recipe>()
        for (source in DataDirectory.directorySources("registries/crushing", recipeResources)) {
            readCrushingSource(source, staged)
        }
        val grouped = IdentityHashMap<Block, MutableList<Recipe>>()
        val comp = mutableListOf<Recipe>()
        for (recipe in staged.activeValues()) {
            grouped.getOrPut(recipe.input, ::mutableListOf).add(recipe)
            if (recipe.compressed) comp.add(recipe)
        }
        val compiled = IdentityHashMap<Block, Array<Recipe>>(grouped.size)
        for ((block, list) in grouped) compiled[block] = list.toTypedArray()
        byInput = compiled
        compressible = comp.toTypedArray()
        RefResolver.logMemoryStats(
            "crushing",
            mapOf("blocks" to compiled.size, "compressed" to compressible.size),
        )
    }

    fun output(
        input: Block,
        metadata: Int?,
    ): ItemStack? {
        val (primary, extras) = matchingOutputs(input, metadata)
        return (primary ?: extras.firstOrNull())?.toItemStack()
    }

    private fun matchingOutputs(
        input: Block,
        metadata: Int?,
    ): Pair<CrushingDrop?, List<CrushingDrop>> {
        val list = byInput[input] ?: return null to emptyList()
        var primary: CrushingDrop? = null
        var extras: MutableList<CrushingDrop>? = null
        for (recipe in list) {
            if (metadata != null && !recipe.metaMask.matchesMeta(metadata)) continue
            if (!recipe.additional) {
                primary = recipe.output
            } else {
                if (extras == null) extras = mutableListOf()
                extras.add(recipe.output)
            }
        }
        return primary to extras.orEmpty()
    }

    fun compressedOutput(
        input: Block,
        metadata: Int?,
    ): ItemStack? =
        compressible
            .firstOrNull {
                compressedVariantMatcher(it.input, it.explicitMetadata, input, metadata)
            }
            ?.output
            ?.toItemStack()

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
                val (primary, extras) = matchingOutputs(block, metadata)
                if (primary == null && extras.isEmpty()) {
                    woodRecipe(block, metadata)
                } else {
                    CrushingRecipe(primary?.toItemStack(), CrushingRecipe.Kind.NORMAL, extras)
                }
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

private class CrushingRow {
    val header = EntryHeader()
    var inputRef: String? = null
    var inputMeta: Int? = null
    var outputRef: String? = null
    var ore: String? = null
    var outputMeta: Int? = null
    var quantity = 1
    var compressed = false
    var additional = false
    var chance = 1f
    var fortuneChance = 0f

    fun readField(
        name: String,
        reader: JsonReader,
    ) {
        if (header.tryReadField(name, reader)) return
        when (name) {
            "input" -> inputRef = reader.nextString()
            "inputMetadata" -> inputMeta = reader.nextIntExact()
            "output" -> outputRef = reader.nextString()
            "ore" -> ore = reader.nextString()
            "outputMetadata" -> outputMeta = reader.nextIntExact()
            "quantity" -> quantity = reader.nextIntExact()
            "compressed" -> compressed = reader.nextBoolean()
            "additional" -> additional = reader.nextBoolean()
            "chance" -> chance = reader.nextFloatFinite()
            "fortuneChance" -> fortuneChance = reader.nextFloatFinite()
            else -> reader.skipValue()
        }
    }
}

private fun readCrushingSource(
    source: DataSource,
    staged: StagedRegistry<CrushingRecipes.Recipe>,
) {
    StreamingJson.forEachObjectInArray(source) { location, reader ->
        val row = CrushingRow()
        while (reader.hasNext()) row.readField(reader.nextName(), reader)
        if (row.header.disabled) {
            staged.disable(row.header.id)
            return@forEachObjectInArray
        }
        if (!row.header.shouldLoad()) return@forEachObjectInArray
        resolveCrushingRow(row, location)?.let { staged.put(row.header.id, it) }
    }
}

private fun resolveCrushingRow(
    row: CrushingRow,
    location: String,
): CrushingRecipes.Recipe? {
    val rawInput = requireNotNull(row.inputRef) { "Missing field: input" }
    val input = resolveCrushingInput(rawInput, row.inputMeta, row.header.isOptional) ?: return null
    validateCrushingProbabilities(row)
    val resolvedOutput = resolveCrushingOutput(row, location)
    return resolvedOutput?.let {
        val drop = CrushingDrop(it, row.chance, row.fortuneChance)
        CrushingRecipes.Recipe(input.first, input.second, drop, row.compressed, row.additional)
    }
}

private fun resolveCrushingInput(
    rawInput: String,
    inputMeta: Int?,
    isOptional: Boolean,
): Pair<Block, Short>? {
    require(inputMeta == null || inputMeta in 0..15) { "Invalid inputMetadata for $rawInput" }
    val resolved =
        if ('@' in rawInput || '|' in rawInput || rawInput.startsWith('$')) {
            RefResolver.resolveBlock(rawInput)
        } else {
            findBlock(rawInput)?.let {
                it to (if (inputMeta == null) META_MASK_ALL else metaMask(inputMeta))
            }
        }
    if (resolved == null) {
        require(isOptional) { "Unknown input block: $rawInput" }
        return null
    }
    val mask = if (inputMeta != null) metaMask(inputMeta) else resolved.second
    return resolved.first to mask
}

private fun validateCrushingProbabilities(row: CrushingRow) {
    require(!row.additional || !row.compressed) { "Only normal recipes can add drops" }
    require(row.chance in 0f..1f && row.fortuneChance >= 0f) { "Invalid drop probability" }
    require((row.chance == 1f && row.fortuneChance == 0f) || row.additional) {
        "Only additional drops can use a probability"
    }
    require(row.quantity in 1..64) { "Invalid output quantity: ${row.quantity}" }
    require((row.outputRef == null) != (row.ore == null)) { "Specify one output item or ore key" }
    require(
        row.outputMeta == null ||
            (row.outputRef != null && row.outputMeta in 0..<OreDictionary.WILDCARD_VALUE)
    ) {
        "Invalid outputMetadata for ${row.outputRef}"
    }
}

private fun resolveCrushingOutput(
    row: CrushingRow,
    location: String,
): CompactStack? {
    val ore = row.ore
    if (ore != null) return RefResolver.resolveItem("ore:$ore*${row.quantity}")
    val base = requireNotNull(row.outputRef)
    val withMeta = if (row.outputMeta != null && '@' !in base) "$base@${row.outputMeta}" else base
    val withCount =
        if (row.quantity > 1 && '*' !in withMeta.substringAfter('@', withMeta)) {
            "$withMeta*${row.quantity}"
        } else {
            withMeta
        }
    val resolved = RefResolver.resolveItem(withCount)
    require(resolved != null || row.header.isOptional) { "$location: unknown output item $base" }
    return resolved
}

private fun findBlock(id: String): Block? =
    if (Block.blockRegistry.containsKey(id)) Block.blockRegistry.getObject(id) as? Block else null

internal class CrushingDrop(
    private val compact: CompactStack,
    private val chance: Float,
    private val fortuneChance: Float,
) {
    val stackSize: Int
        get() = compact.stackSize

    fun toItemStack(): ItemStack = compact.toItemStack()

    fun rolls(
        random: Random,
        fortune: Int,
    ): Boolean =
        chance >= 1f || random.nextFloat() < chance + fortuneChance * fortune.coerceAtLeast(0)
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
    private val output: ItemStack?,
    val kind: Kind,
    private val additionalOutputs: List<CrushingDrop> = emptyList(),
) {
    val hasPrimaryOutput: Boolean
        get() = output != null

    enum class Kind {
        NORMAL,
        COMPRESSED,
        ORE,
        SAWDUST,
    }

    fun roll(
        random: Random,
        fortune: Int,
    ): List<ItemStack> = buildList {
        if (output != null) {
            val quantity =
                when (kind) {
                    Kind.NORMAL -> {
                        output.stackSize
                    }

                    Kind.COMPRESSED -> {
                        COMPRESSION_AMOUNT
                    }

                    Kind.ORE -> {
                        (BASE_ORE_FRAGMENTS + random.nextInt(2)) *
                            fortuneMultiplier(random, fortune)
                    }

                    Kind.SAWDUST -> {
                        BASE_SAWDUST +
                            random.nextInt(SAWDUST_VARIATION) +
                            random.nextInt(fortune.coerceAtLeast(0) + 1)
                    }
                }
            addStackCopies(output, quantity)
        }
        for (drop in additionalOutputs) {
            if (drop.rolls(random, fortune)) {
                addStackCopies(drop.toItemStack(), drop.stackSize)
            }
        }
    }
}
