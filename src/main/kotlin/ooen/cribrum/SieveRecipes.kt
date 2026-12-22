package ooen.cribrum

import com.google.gson.JsonArray
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.util.IdentityHashMap
import java.util.Random
import net.minecraft.block.Block
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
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
import ooen.core.data.StreamingJson.nextDoubleFinite
import ooen.core.data.StreamingJson.nextIntExact
import ooen.core.data.StreamingJson.nextStringList
import ooen.core.data.firstMeta
import ooen.core.data.matchesMeta
import ooen.core.data.metaMask
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm
import ooen.tool.fortuneMultiplier

internal object SieveRecipes {
    private const val RESOURCE = "/ooen/cribrum/sieve_drops.json"
    private const val METAL_TIERS = "/ooen/cribrum/metal_tiers.json"

    // Vanilla fish metadata, repeated in proportion to each catch's weight.
    private val fishByRoll = intArrayOf(0, 0, 0, 1, 1, 2, 3)

    data class Input(
        val block: Block,
        val metadata: Int = 0,
    ) {
        companion object {
            fun fromStack(stack: ItemStack): Input? =
                stack
                    .takeIf { it.stackSize > 0 }
                    ?.let { Input(Block.getBlockFromItem(it.item), it.itemDamage) }
        }
    }

    // Compact drop representation: no per-drop LinkedHashMap or redundant List<ItemStack>.
    class Drop
    private constructor(
        internal val metaMask: Short,
        private val minTierOrdinal: Byte,
        private val basePercent: Double,
        private val customChances: DoubleArray?,
        val requiresWater: Boolean,
        private val singleOutput: CompactStack?,
        private val multiOutputs: Array<CompactStack>?,
    ) {
        constructor(
            outputs: List<ItemStack>,
            minimumMesh: MeshTier,
            percent: Double,
            requiresWater: Boolean = false,
            metaMask: Short = META_MASK_ALL,
            customChances: DoubleArray? = null,
        ) : this(
            metaMask = metaMask,
            minTierOrdinal = minimumMesh.ordinal.toByte(),
            basePercent = percent,
            customChances = customChances,
            requiresWater = requiresWater,
            singleOutput = if (outputs.size == 1) CompactStack.from(outputs[0]) else null,
            multiOutputs =
                if (outputs.size > 1) Array(outputs.size) { CompactStack.from(outputs[it]) }
                else null,
        ) {
            require(percent > 0.0 && percent <= 100.0) { "Base drop chance must be in (0, 100]" }
        }

        val outputs: List<ItemStack>
            get() =
                when {
                    singleOutput != null -> listOf(singleOutput.toItemStack())
                    multiOutputs != null -> multiOutputs.map(CompactStack::toItemStack)
                    else -> emptyList()
                }

        fun chanceFor(tier: MeshTier): Double? {
            if (customChances != null) {
                val c = customChances[tier.ordinal]
                return if (c > 0.0) c else null
            }
            val start = MeshTier.progression.indexOfFirst { it.ordinal == minTierOrdinal.toInt() }
            val current = MeshTier.progression.indexOf(tier)
            if (start < 0 || current < start) return null
            val mult = CribrumConfig.sieve.meshTierMultiplier
            var chance = basePercent
            repeat(current - start) { chance = (chance * mult).coerceAtMost(100.0) }
            return chance
        }

        val chances: Map<MeshTier, Double>
            get() = buildMap {
                for (mesh in MeshTier.progression) {
                    chanceFor(mesh)?.let { put(mesh, it) }
                }
            }

        internal fun pickOutput(random: Random): CompactStack? =
            singleOutput ?: multiOutputs?.let { it[random.nextInt(it.size)] }

        companion object {
            internal fun compact(
                compactOutputs: List<CompactStack>,
                minimumMesh: MeshTier,
                percent: Double,
                requiresWater: Boolean,
                metaMask: Short,
                customChances: DoubleArray? = null,
            ): Drop {
                require(percent > 0.0 && percent <= 100.0) {
                    "Base drop chance must be in (0, 100]"
                }
                return Drop(
                    metaMask = metaMask,
                    minTierOrdinal = minimumMesh.ordinal.toByte(),
                    basePercent = percent,
                    customChances = customChances,
                    requiresWater = requiresWater,
                    singleOutput = if (compactOutputs.size == 1) compactOutputs[0] else null,
                    multiOutputs =
                        if (compactOutputs.size > 1) compactOutputs.toTypedArray() else null,
                )
            }
        }
    }

    private val recipeResources = mutableListOf(RESOURCE)
    private val additionalDrops = mutableMapOf<Input, MutableList<Drop>>()
    private var byBlock: IdentityHashMap<Block, Array<Drop>> = IdentityHashMap()

    fun entries(): Map<Input, List<Drop>> = buildMap {
        val grouped = linkedMapOf<Input, MutableList<Drop>>()
        for ((block, blockDrops) in byBlock) {
            for (drop in blockDrops) {
                val meta =
                    if (drop.metaMask == META_MASK_ALL) {
                        OreDictionary.WILDCARD_VALUE
                    } else {
                        drop.metaMask.firstMeta()
                    }
                grouped.getOrPut(Input(block, meta), ::mutableListOf).add(drop)
            }
        }
        putAll(grouped)
    }

    fun addRecipeResource(path: String) {
        if (path !in recipeResources) recipeResources.add(path)
    }

    fun addDrops(
        input: Input,
        recipes: List<Drop>,
    ) {
        val mask =
            if (input.metadata == OreDictionary.WILDCARD_VALUE) {
                META_MASK_ALL
            } else {
                metaMask(input.metadata)
            }
        val wrapped = recipes.map { drop ->
            if (drop.metaMask == mask) {
                drop
            } else {
                Drop(
                    drop.outputs,
                    MeshTier.entries.first { drop.chanceFor(it) != null },
                    drop.chances.values.first(),
                    drop.requiresWater,
                    mask,
                )
            }
        }
        additionalDrops.getOrPut(input, ::mutableListOf).addAll(wrapped)
    }

    fun dropsFor(input: Input): List<Drop> {
        val list = byBlock[input.block] ?: return emptyList()
        val wildcard = input.metadata == OreDictionary.WILDCARD_VALUE
        val result = ArrayList<Drop>(list.size)
        for (drop in list) {
            if (
                (wildcard && drop.metaMask == META_MASK_ALL) ||
                    (!wildcard && drop.metaMask.matchesMeta(input.metadata))
            ) {
                result.add(drop)
            }
        }
        return result
    }

    fun load() {
        val metalTiers = readMetalTiers()
        val metalsByTier = MetalCatalog.names().groupBy { metalTiers[it] ?: MeshTier.IRON }
        val staged = StagedRegistry<Pair<Block, Drop>>()
        val sources = DataDirectory.directorySources("registries/sieve", recipeResources)
        for (source in sources) {
            readSieveSource(source, metalsByTier, staged)
        }
        val grouped = IdentityHashMap<Block, MutableList<Drop>>()
        for ((block, drop) in staged.activeValues()) {
            grouped.getOrPut(block, ::mutableListOf).add(drop)
        }
        for ((input, recipes) in additionalDrops) {
            grouped.getOrPut(input.block, ::mutableListOf).addAll(recipes)
        }
        val compiled = IdentityHashMap<Block, Array<Drop>>(grouped.size)
        for ((block, list) in grouped) {
            compiled[block] = list.toTypedArray()
        }
        byBlock = compiled
        RefResolver.logMemoryStats(
            "sieve",
            mapOf("blocks" to compiled.size, "drops" to compiled.values.sumOf { it.size }),
        )
    }

    private fun readMetalTiers(): Map<String, MeshTier> {
        val source =
            DataDirectory.singleSource("registries/sieve_metal_tiers.json", METAL_TIERS)
                ?: return emptyMap()
        val map = hashMapOf<String, MeshTier>()
        StreamingJson.forEachObjectInArray(source) { location, reader ->
            var tier: MeshTier? = null
            var metals: List<String> = emptyList()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "minimumMesh" -> tier = MeshTier.valueOf(reader.nextString())
                    "metals" -> metals = reader.nextStringList()
                    else -> reader.skipValue()
                }
            }
            val resolvedTier = requireNotNull(tier) { "Missing field: minimumMesh" }
            for (metal in metals) {
                require(map.put(metal, resolvedTier) == null) {
                    "$location: duplicate metal $metal"
                }
            }
        }
        return map
    }

    fun acceptsInput(
        stack: ItemStack,
        hasWater: Boolean = false,
    ): Boolean {
        val input = Input.fromStack(stack) ?: return false
        return dropsFor(input).any { drop ->
            (hasWater || !drop.requiresWater) &&
                MeshTier.progression.any { it.isAvailable() && drop.chanceFor(it) != null }
        }
    }

    fun inputFor(
        input: Input,
        tier: MeshTier,
        hasWater: Boolean = false,
    ): Input? = input.takeIf {
        dropsFor(it).any { drop ->
            drop.chanceFor(tier) != null && (hasWater || !drop.requiresWater)
        }
    }

    fun roll(
        input: Input,
        tier: MeshTier,
        random: Random,
        mesh: ItemStack,
        batches: Int = 1,
    ): List<ItemStack> =
        rollDrops(dropsFor(input).filterNot(Drop::requiresWater), tier, random, mesh, batches)

    fun rollDrops(
        inputDrops: List<Drop>,
        tier: MeshTier,
        random: Random,
        mesh: ItemStack,
        batches: Int,
    ): List<ItemStack> = buildList {
        val fortune = EnchantmentHelper.getEnchantmentLevel(Enchantment.fortune.effectId, mesh)
        repeat(batches) { addAll(rollBatch(inputDrops, tier, random, fortune)) }

        val fishingLuck =
            EnchantmentHelper.getEnchantmentLevel(LUCK_OF_THE_SEA.effectId, mesh)
                .coerceIn(0, LUCK_OF_THE_SEA.maxLevel)
        if (fishingLuck > 0) {
            val count =
                Math.round(random.nextGaussian() + fishingLuck / 2.0)
                    .toInt()
                    .coerceIn(0, fishingLuck)
            repeat(count) {
                val variant = fishByRoll[random.nextInt(fishByRoll.size)]
                add(ItemStack(Items.fish, 1, variant))
            }
        }
    }

    private fun rollBatch(
        drops: List<Drop>,
        tier: MeshTier,
        random: Random,
        fortune: Int,
    ): List<ItemStack> = buildList {
        for (drop in drops) {
            val chance = drop.chanceFor(tier) ?: continue
            repeat(fortuneMultiplier(random, fortune)) {
                if (chance == 100.0 || random.nextDouble() * 100 < chance) {
                    val picked = drop.pickOutput(random) ?: continue
                    addStackCopies(picked.toItemStack(), picked.stackSize)
                }
            }
        }
    }
}

internal fun readSieveDrops(
    path: String,
    entries: JsonArray,
    metalsByTier: Map<MeshTier, List<String>>,
): List<Pair<SieveRecipes.Input, SieveRecipes.Drop>> {
    val staged = StagedRegistry<Pair<Block, SieveRecipes.Drop>>()
    val json = entries.toString()
    readSieveSource(
        DataSource(path) { json.byteInputStream() },
        metalsByTier,
        staged,
        strictOverride = true,
    )
    return staged.activeValues().map { (block, drop) ->
        val meta =
            if (drop.metaMask == META_MASK_ALL) OreDictionary.WILDCARD_VALUE
            else drop.metaMask.firstMeta()
        SieveRecipes.Input(block, meta) to drop
    }
}

private fun readSieveSource(
    source: DataSource,
    metalsByTier: Map<MeshTier, List<String>>,
    staged: StagedRegistry<Pair<Block, SieveRecipes.Drop>>,
    strictOverride: Boolean? = null,
) {
    StreamingJson.forEachObjectInArray(source, strictOverride) { _, reader ->
        var id: String? = null
        var disabled = false
        var optional = false
        var required: Boolean? = null
        var conditions: List<Condition> = emptyList()
        var inputRef: String? = null
        var inputMeta: Int? = null
        var minimumMesh: String? = null
        var percent: Double? = null
        var requiresWater = false
        var form: String? = null
        var metal: String? = null
        var ore: String? = null
        var outputRef: String? = null
        var outputMeta: Int? = null
        var preferredItem: String? = null
        var preferredMeta: Int? = null
        var customChances: DoubleArray? = null

        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = reader.nextString()
                "disabled" -> disabled = reader.nextBoolean()
                "optional" -> optional = reader.nextBoolean()
                "required" -> required = reader.nextBoolean()
                "conditions" -> conditions = ConditionEvaluator.readConditionList(reader)
                "input" -> inputRef = requireNonNullString(reader, "input")
                "inputMetadata" -> inputMeta = reader.nextIntExact()
                "minimumMesh" -> minimumMesh = requireNonNullString(reader, "minimumMesh")
                "percent" -> percent = reader.nextDoubleFinite()
                "requiresWater" -> requiresWater = reader.nextBoolean()
                "form" -> form = reader.nextString()
                "metal" -> metal = reader.nextString()
                "ore" -> ore = reader.nextString()
                "output" -> outputRef = requireNonNullString(reader, "output")
                "metadata" -> outputMeta = reader.nextIntExact()
                "preferredOutput" -> {
                    val (pItem, pMeta) = readPreferredOutput(reader)
                    preferredItem = pItem
                    preferredMeta = pMeta
                }
                "chances" -> customChances = readCustomChances(reader)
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
        val resolvedInput =
            resolveSieveInput(rawInput, inputMeta, isOptional) ?: return@forEachObjectInArray
        val (block, mask) = resolvedInput

        val minimum = MeshTier.valueOf(requireNotNull(minimumMesh) { "Missing field: minimumMesh" })
        val chance = requireNotNull(percent) { "Missing field: percent" }
        val outputs =
            resolveSieveOutputs(
                form = form,
                metal = metal,
                ore = ore,
                outputRef = outputRef,
                outputMeta = outputMeta,
                preferredItem = preferredItem,
                preferredMeta = preferredMeta,
                isOptional = isOptional,
                metals = metalsByTier[minimum].orEmpty(),
            )
        if (outputs.isEmpty()) return@forEachObjectInArray

        staged.put(
            id,
            block to
                SieveRecipes.Drop.compact(
                    compactOutputs = outputs,
                    minimumMesh = minimum,
                    percent = chance,
                    requiresWater = requiresWater,
                    metaMask = mask,
                    customChances = customChances,
                ),
        )
    }
}

private fun requireNonNullString(
    reader: JsonReader,
    field: String,
): String {
    if (reader.peek() == JsonToken.NULL) {
        reader.nextNull()
        throw UnsupportedOperationException("Null field: $field")
    }
    return reader.nextString()
}

private fun readPreferredOutput(reader: JsonReader): Pair<String, Int?> {
    var item: String? = null
    var meta: Int? = null
    reader.beginObject()
    while (reader.hasNext()) {
        when (reader.nextName()) {
            "item" -> item = reader.nextString()
            "metadata" -> meta = reader.nextIntExact()
            else -> reader.skipValue()
        }
    }
    reader.endObject()
    return requireNotNull(item) { "Missing field: item" } to meta
}

private fun readCustomChances(reader: JsonReader): DoubleArray {
    val chances = DoubleArray(MeshTier.entries.size)
    reader.beginObject()
    while (reader.hasNext()) {
        val tier = MeshTier.valueOf(reader.nextName())
        val value = reader.nextDoubleFinite()
        require(value > 0.0 && value <= 100.0) { "Invalid chance for $tier: $value" }
        chances[tier.ordinal] = value
    }
    reader.endObject()
    return chances
}

private fun resolveSieveInput(
    rawInput: String,
    inputMeta: Int?,
    isOptional: Boolean,
): Pair<Block, Short>? {
    if (inputMeta != null) require(inputMeta in 0..15) { "Invalid input metadata: $inputMeta" }
    val resolved =
        if ('@' in rawInput || '|' in rawInput || rawInput.startsWith('$')) {
            RefResolver.resolveBlock(rawInput)
        } else {
            val block =
                if (Block.blockRegistry.containsKey(rawInput)) {
                    Block.blockRegistry.getObject(rawInput) as? Block
                } else {
                    null
                }
            block?.let { it to metaMask(inputMeta ?: 0) }
        }
    if (resolved == null) {
        if (isOptional) return null
        throw IllegalArgumentException("Unknown input block: $rawInput")
    }
    require(Item.getItemFromBlock(resolved.first) != null) {
        "Input block has no item: $rawInput"
    }
    val finalMask = if (inputMeta != null) metaMask(inputMeta) else resolved.second
    return resolved.first to finalMask
}

private fun resolveSieveOutputs(
    form: String?,
    metal: String?,
    ore: String?,
    outputRef: String?,
    outputMeta: Int?,
    preferredItem: String?,
    preferredMeta: Int?,
    isOptional: Boolean,
    metals: List<String>,
): List<CompactStack> {
    if (outputMeta != null) {
        require(outputMeta in 0..<OreDictionary.WILDCARD_VALUE) {
            "Invalid metadata: $outputMeta"
        }
    }
    if (preferredMeta != null) {
        require(preferredMeta in 0..<OreDictionary.WILDCARD_VALUE) {
            "Invalid metadata: $preferredMeta"
        }
    }
    return when {
        form != null -> {
            val resolvedForm = MetalForm.valueOf(form)
            val outputMetals = metal?.let(::listOf) ?: metals
            outputMetals.mapNotNull { m ->
                MetalCatalog.candidates(m, resolvedForm).firstOrNull()?.let(CompactStack::from)
            }
        }

        ore != null -> {
            listOfNotNull(RefResolver.resolveItem("ore:$ore"))
        }

        else -> {
            val preferred = preferredItem?.let { id ->
                val ref = if (preferredMeta != null && '@' !in id) "$id@$preferredMeta" else id
                RefResolver.resolveItem(ref)
            }
            if (preferred != null) return listOf(preferred)
            val rawOutput = requireNotNull(outputRef) { "Missing field: output" }
            val ref =
                if (outputMeta != null && '@' !in rawOutput && !rawOutput.startsWith("metal:")) {
                    "$rawOutput@$outputMeta"
                } else {
                    rawOutput
                }
            val resolved = RefResolver.resolveItems(ref, metals)
            if (resolved.isEmpty() && !isOptional) {
                throw IllegalArgumentException("Unknown output item: $rawOutput")
            }
            resolved
        }
    }
}
