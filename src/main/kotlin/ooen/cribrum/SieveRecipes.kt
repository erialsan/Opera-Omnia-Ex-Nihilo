package ooen.cribrum

import com.google.gson.JsonArray
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.util.IdentityHashMap
import java.util.Random
import kotlin.math.roundToInt
import net.minecraft.block.Block
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.init.Items
import net.minecraft.item.Item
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
import ooen.core.data.StreamingJson.nextDoubleFinite
import ooen.core.data.StreamingJson.nextIntExact
import ooen.core.data.StreamingJson.nextStringList
import ooen.core.data.firstMeta
import ooen.core.data.matchesMeta
import ooen.core.data.metaMask
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm
import ooen.tool.fortuneMultiplier

private const val SIEVE_RESOURCE = "/ooen/cribrum/sieve_drops.json"
private const val SIEVE_METAL_TIERS = "/ooen/cribrum/metal_tiers.json"

// Vanilla fish metadata, repeated in proportion to each catch's weight.
private val fishByRoll = intArrayOf(0, 0, 0, 1, 1, 2, 3)

internal data class DropSpec(
    val metaMask: Short,
    val minimumMesh: MeshTier,
    val basePercent: Double,
    val requiresWater: Boolean = false,
    val customChances: DoubleArray? = null,
)

internal object SieveRecipes {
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
        private val outputsArray: Array<CompactStack>,
    ) {
        constructor(
            outputs: List<ItemStack>,
            minimumMesh: MeshTier,
            percent: Double,
            requiresWater: Boolean = false,
            metaMask: Short = META_MASK_ALL,
        ) : this(
            metaMask = metaMask,
            minTierOrdinal = minimumMesh.ordinal.toByte(),
            basePercent = percent,
            customChances = null,
            requiresWater = requiresWater,
            outputsArray = Array(outputs.size) { CompactStack.from(outputs[it]) },
        ) {
            require(percent > 0.0 && percent <= 100.0) { "Base drop chance must be in (0, 100]" }
        }

        val outputs: List<ItemStack>
            get() = outputsArray.map(CompactStack::toItemStack)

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

        internal fun matchesMetadata(metadata: Int): Boolean =
            if (metadata == OreDictionary.WILDCARD_VALUE) {
                metaMask == META_MASK_ALL
            } else {
                metaMask.matchesMeta(metadata)
            }

        internal fun pickOutput(random: Random): CompactStack? =
            when (outputsArray.size) {
                0 -> null
                1 -> outputsArray[0]
                else -> outputsArray[random.nextInt(outputsArray.size)]
            }

        companion object {
            internal fun fromCompact(
                compactOutputs: List<CompactStack>,
                spec: DropSpec,
            ): Drop {
                require(spec.basePercent > 0.0 && spec.basePercent <= 100.0) {
                    "Base drop chance must be in (0, 100]"
                }
                return Drop(
                    metaMask = spec.metaMask,
                    minTierOrdinal = spec.minimumMesh.ordinal.toByte(),
                    basePercent = spec.basePercent,
                    customChances = spec.customChances,
                    requiresWater = spec.requiresWater,
                    outputsArray = compactOutputs.toTypedArray(),
                )
            }
        }
    }

    private val recipeResources = mutableListOf(SIEVE_RESOURCE)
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
                val tier = MeshTier.entries.first { drop.chanceFor(it) != null }
                Drop(drop.outputs, tier, drop.chances.values.first(), drop.requiresWater, mask)
            }
        }
        additionalDrops.getOrPut(input, ::mutableListOf).addAll(wrapped)
    }

    fun dropsFor(input: Input): List<Drop> =
        byBlock[input.block]?.filter { it.matchesMetadata(input.metadata) }.orEmpty()

    fun load() {
        val metalTiers = readSieveMetalTiers()
        val metalsByTier = MetalCatalog.names().groupBy { metalTiers[it] ?: MeshTier.IRON }
        val staged = StagedRegistry<Pair<Block, Drop>>()
        for (source in DataDirectory.directorySources("registries/sieve", recipeResources)) {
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
        for ((block, list) in grouped) compiled[block] = list.toTypedArray()
        byBlock = compiled
        RefResolver.logMemoryStats(
            "sieve",
            mapOf("blocks" to compiled.size, "drops" to compiled.values.sumOf { it.size }),
        )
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
        repeat(batches) { addAll(rollSieveBatch(inputDrops, tier, random, fortune)) }
        addFishingBonus(random, mesh, this)
    }
}

private fun rollSieveBatch(
    drops: List<SieveRecipes.Drop>,
    tier: MeshTier,
    random: Random,
    fortune: Int,
): List<ItemStack> = buildList {
    for (drop in drops) {
        val chance = drop.chanceFor(tier) ?: continue
        repeat(fortuneMultiplier(random, fortune)) {
            if (chance == 100.0 || random.nextDouble() * 100 < chance) {
                drop.pickOutput(random)?.let { picked ->
                    addStackCopies(picked.toItemStack(), picked.stackSize)
                }
            }
        }
    }
}

private fun addFishingBonus(
    random: Random,
    mesh: ItemStack,
    target: MutableList<ItemStack>,
) {
    val fishingLuck =
        EnchantmentHelper.getEnchantmentLevel(LUCK_OF_THE_SEA.effectId, mesh)
            .coerceIn(0, LUCK_OF_THE_SEA.maxLevel)
    if (fishingLuck <= 0) return
    val count = (random.nextGaussian() + fishingLuck / 2.0).roundToInt().coerceIn(0, fishingLuck)
    repeat(count) {
        target.add(ItemStack(Items.fish, 1, fishByRoll[random.nextInt(fishByRoll.size)]))
    }
}

private fun readSieveMetalTiers(): Map<String, MeshTier> {
    val source =
        DataDirectory.singleSource("registries/sieve_metal_tiers.json", SIEVE_METAL_TIERS)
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
            require(map.put(metal, resolvedTier) == null) { "$location: duplicate metal $metal" }
        }
    }
    return map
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
            if (drop.metaMask == META_MASK_ALL) {
                OreDictionary.WILDCARD_VALUE
            } else {
                drop.metaMask.firstMeta()
            }
        SieveRecipes.Input(block, meta) to drop
    }
}

private class SieveRow {
    val header = EntryHeader()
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

    fun readField(
        name: String,
        reader: JsonReader,
    ) {
        if (header.tryReadField(name, reader)) return
        if (!readInputOrRuleField(name, reader)) readOutputField(name, reader)
    }

    private fun readInputOrRuleField(
        name: String,
        reader: JsonReader,
    ): Boolean =
        when (name) {
            "input" -> {
                inputRef = requireNonNullString(reader, "input")
                true
            }

            "inputMetadata" -> {
                inputMeta = reader.nextIntExact()
                true
            }

            "minimumMesh" -> {
                minimumMesh = requireNonNullString(reader, "minimumMesh")
                true
            }

            "percent" -> {
                percent = reader.nextDoubleFinite()
                true
            }

            "requiresWater" -> {
                requiresWater = reader.nextBoolean()
                true
            }

            "chances" -> {
                customChances = readCustomChances(reader)
                true
            }

            else -> {
                false
            }
        }

    private fun readOutputField(
        name: String,
        reader: JsonReader,
    ) {
        when (name) {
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
            else -> reader.skipValue()
        }
    }

    fun resolve(metalsByTier: Map<MeshTier, List<String>>): Pair<Block, SieveRecipes.Drop>? {
        val rawInput = requireNotNull(inputRef) { "Missing field: input" }
        val input = resolveInput(rawInput) ?: return null
        val minimum = MeshTier.valueOf(requireNotNull(minimumMesh) { "Missing field: minimumMesh" })
        val chance = requireNotNull(percent) { "Missing field: percent" }
        val outputs = resolveOutputs(metalsByTier[minimum].orEmpty())
        return if (outputs.isEmpty()) {
            null
        } else {
            val spec = DropSpec(input.second, minimum, chance, requiresWater, customChances)
            input.first to SieveRecipes.Drop.fromCompact(outputs, spec)
        }
    }

    private fun resolveInput(rawInput: String): Pair<Block, Short>? {
        val meta = inputMeta
        if (meta != null) require(meta in 0..15) { "Invalid input metadata: $meta" }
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
                block?.let { it to metaMask(meta ?: 0) }
            }
        if (resolved == null) {
            require(header.isOptional) { "Unknown input block: $rawInput" }
            return null
        }
        require(Item.getItemFromBlock(resolved.first) != null) {
            "Input block has no item: $rawInput"
        }
        return resolved.first to (if (meta != null) metaMask(meta) else resolved.second)
    }

    private fun resolveOutputs(metals: List<String>): List<CompactStack> {
        validateOutputMeta(outputMeta)
        validateOutputMeta(preferredMeta)
        return when {
            form != null -> resolveFormOutputs(requireNotNull(form), metal, metals)
            ore != null -> listOfNotNull(RefResolver.resolveItem("ore:$ore"))
            else -> resolveItemOrPreferredOutputs(metals)
        }
    }

    private fun validateOutputMeta(meta: Int?) {
        require(meta == null || meta in 0..<OreDictionary.WILDCARD_VALUE) {
            "Invalid metadata: $meta"
        }
    }

    private fun resolveFormOutputs(
        formName: String,
        singleMetal: String?,
        tierMetals: List<String>,
    ): List<CompactStack> {
        val metalForm = MetalForm.valueOf(formName)
        val outputMetals = singleMetal?.let(::listOf) ?: tierMetals
        return outputMetals.mapNotNull { name ->
            MetalCatalog.candidates(name, metalForm).firstOrNull()?.let(CompactStack::from)
        }
    }

    private fun resolveItemOrPreferredOutputs(metals: List<String>): List<CompactStack> {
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
        require(resolved.isNotEmpty() || header.isOptional) { "Unknown output item: $rawOutput" }
        return resolved
    }
}

private fun readSieveSource(
    source: DataSource,
    metalsByTier: Map<MeshTier, List<String>>,
    staged: StagedRegistry<Pair<Block, SieveRecipes.Drop>>,
    strictOverride: Boolean? = null,
) {
    StreamingJson.forEachObjectInArray(source, strictOverride) { _, reader ->
        val row = SieveRow()
        while (reader.hasNext()) row.readField(reader.nextName(), reader)
        if (row.header.disabled) {
            staged.disable(row.header.id)
            return@forEachObjectInArray
        }
        if (!row.header.shouldLoad()) return@forEachObjectInArray
        val resolved = row.resolve(metalsByTier) ?: return@forEachObjectInArray
        staged.put(row.header.id, resolved)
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
