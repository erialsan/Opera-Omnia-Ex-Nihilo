package ooen.malleus

import java.util.IdentityHashMap
import java.util.Random
import net.minecraft.block.Block
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.compressio.COMPRESSION_AMOUNT
import ooen.compressio.CompressedBlocks
import ooen.core.addStackCopies
import ooen.core.data.CompactStack
import ooen.core.data.Condition
import ooen.core.data.ConditionEvaluator
import ooen.core.data.DataDirectory
import ooen.core.data.DataSource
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

internal object CrushingRecipes {
    private const val RESOURCE = "/ooen/malleus/crushing_recipes.json"
    private val recipeResources = mutableListOf(RESOURCE)

    private class Recipe(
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
            readSource(source, staged)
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

    private fun readSource(
        source: DataSource,
        staged: StagedRegistry<Recipe>,
    ) {
        StreamingJson.forEachObjectInArray(source) { location, reader ->
            var id: String? = null
            var disabled = false
            var optional = false
            var required: Boolean? = null
            var conditions: List<Condition> = emptyList()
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

            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "id" -> id = reader.nextString()
                    "disabled" -> disabled = reader.nextBoolean()
                    "optional" -> optional = reader.nextBoolean()
                    "required" -> required = reader.nextBoolean()
                    "conditions" -> conditions = ConditionEvaluator.readConditionList(reader)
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

            if (disabled) {
                staged.disable(id)
                return@forEachObjectInArray
            }
            if (conditions.isNotEmpty() && !ConditionEvaluator.evaluateAll(conditions)) {
                return@forEachObjectInArray
            }

            val isOptional = optional || required == false
            val rawInput = requireNotNull(inputRef) { "Missing field: input" }
            if (inputMeta != null) {
                require(inputMeta in 0..15) { "Invalid inputMetadata for $rawInput" }
            }
            val resolvedInput =
                if ('@' in rawInput || '|' in rawInput || rawInput.startsWith('$')) {
                    RefResolver.resolveBlock(rawInput)
                } else {
                    findBlock(rawInput)?.let {
                        it to (if (inputMeta == null) META_MASK_ALL else metaMask(inputMeta))
                    }
                }
            if (resolvedInput == null) {
                if (isOptional) return@forEachObjectInArray
                throw IllegalArgumentException("Unknown input block: $rawInput")
            }
            require(!additional || !compressed) { "Only normal recipes can add drops" }
            require(chance in 0f..1f && fortuneChance >= 0f) { "Invalid drop probability" }
            require((chance == 1f && fortuneChance == 0f) || additional) {
                "Only additional drops can use a probability"
            }
            require(quantity in 1..64) { "Invalid output quantity: $quantity" }
            require((outputRef == null) != (ore == null)) {
                "Specify one output item or ore key"
            }
            if (outputMeta != null) {
                require(outputRef != null && outputMeta in 0..<OreDictionary.WILDCARD_VALUE) {
                    "Invalid outputMetadata for $outputRef"
                }
            }

            val resolvedOutput =
                if (ore != null) {
                    RefResolver.resolveItem("ore:$ore*$quantity")
                } else {
                    val base = requireNotNull(outputRef)
                    val withMeta =
                        if (outputMeta != null && '@' !in base) "$base@$outputMeta" else base
                    val withCount =
                        if (quantity > 1 && '*' !in withMeta.substringAfter('@', withMeta)) {
                            "$withMeta*$quantity"
                        } else {
                            withMeta
                        }
                    RefResolver.resolveItem(withCount).also { resolved ->
                        if (resolved == null && !isOptional) {
                            throw IllegalArgumentException("$location: unknown output item $base")
                        }
                    }
                } ?: return@forEachObjectInArray

            val mask = if (inputMeta != null) metaMask(inputMeta) else resolvedInput.second
            staged.put(
                id,
                Recipe(
                    resolvedInput.first,
                    mask,
                    CrushingDrop(resolvedOutput, chance, fortuneChance),
                    compressed,
                    additional,
                ),
            )
        }
    }

    fun output(
        input: Block,
        metadata: Int?,
    ): ItemStack? = matchingOutputs(input, metadata).firstOrNull()?.toItemStack()

    private fun matchingOutputs(
        input: Block,
        metadata: Int?,
    ): List<CrushingDrop> {
        val list = byInput[input] ?: return emptyList()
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
        return when {
            primary == null && extras == null -> emptyList()
            primary != null && extras == null -> listOf(primary)
            primary == null -> extras.orEmpty()
            else -> listOf(primary) + extras.orEmpty()
        }
    }

    fun compressedOutput(
        input: Block,
        metadata: Int?,
    ): ItemStack? =
        compressible
            .firstOrNull {
                CompressedBlocks.hasVariant(it.input, it.explicitMetadata, input, metadata)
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
                val drops = matchingOutputs(block, metadata)
                val primary = drops.firstOrNull() ?: return woodRecipe(block, metadata)
                CrushingRecipe(primary.toItemStack(), CrushingRecipe.Kind.NORMAL, drops.drop(1))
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
                if (drop.rolls(random, fortune)) {
                    addStackCopies(drop.toItemStack(), drop.stackSize)
                }
            }
        }
    }
}
