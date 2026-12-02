package ooen.cribrum

import com.google.gson.JsonObject
import com.gtnewhorizon.gtnhlib.util.ItemUtil
import java.util.Random
import net.minecraft.block.Block
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.BundledJson
import ooen.addStackCopies
import ooen.compressio.CompressedBlocks
import ooen.concreteOreStacks
import ooen.fortuneMultiplier
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm

internal object SieveRecipes {
    private const val RESOURCE = "/ooen/cribrum/sieve_drops.json"
    private const val METAL_TIERS = "/ooen/cribrum/metal_tiers.json"
    private const val DEFAULT_METAL_TIER = 2
    private const val MAX_METAL_TIER = 4
    private const val EMERALD_CHANCE_MULTIPLIER = 1.15
    // Vanilla fish metadata, repeated in proportion to each catch's weight.
    private val fishByRoll = intArrayOf(0, 0, 0, 1, 1, 2, 3)

    data class Input(
        val block: Block,
        val metadata: Int = 0,
    )

    class Drop(
        val outputs: List<ItemStack>,
        chances: Map<MeshTier, Double>,
    ) {
        val chances: Map<MeshTier, Double> = chances.let { base ->
            val diamond = base[MeshTier.DIAMOND] ?: return@let base
            val emerald = base[MeshTier.EMERALD] ?: return@let base
            val boosted = (diamond * EMERALD_CHANCE_MULTIPLIER).coerceAtMost(100.0)
            if (emerald >= boosted) return@let base

            buildMap {
                putAll(base)
                put(MeshTier.EMERALD, boosted)
                base[MeshTier.NETHERITE]?.let { put(MeshTier.NETHERITE, maxOf(it, boosted)) }
            }
        }
    }

    private val recipeResources = mutableListOf(RESOURCE)
    private val additionalDrops = mutableMapOf<Input, MutableList<Drop>>()
    private lateinit var drops: Map<Input, List<Drop>>

    fun entries(): Map<Input, List<Drop>> = drops

    fun addRecipeResource(path: String) {
        recipeResources.add(path)
    }

    fun addDrops(input: Input, recipes: List<Drop>) {
        additionalDrops.getOrPut(input, ::mutableListOf).addAll(recipes)
    }

    fun dropsFor(input: Input): List<Drop> {
        val exact = drops[input].orEmpty()
        if (input.metadata == OreDictionary.WILDCARD_VALUE) return exact
        val wildcard = drops[Input(input.block, OreDictionary.WILDCARD_VALUE)] ?: return exact
        return exact + wildcard
    }

    fun load() {
        val metalTiers = buildMap {
            for (element in BundledJson.readArray(METAL_TIERS)) {
                val row = element.asJsonObject
                val tier = row.get("tier").asBigDecimal.intValueExact()
                require(tier in 1..MAX_METAL_TIER) {
                    "$METAL_TIERS: tier must be from 1 to $MAX_METAL_TIER"
                }
                for (metal in row.getAsJsonArray("metals")) {
                    require(put(metal.asString, tier) == null) {
                        "$METAL_TIERS: duplicate metal ${metal.asString}"
                    }
                }
            }
        }
        val metalsByTier = MetalCatalog.names().groupBy { metalTiers[it] ?: DEFAULT_METAL_TIER }
        drops =
            recipeResources
                .flatMap { readDrops(it, metalsByTier) }
                .plus(additionalDrops.flatMap { (input, recipes) -> recipes.map { input to it } })
                .groupBy({ it.first }, { it.second })
    }

    private fun readDrops(
        path: String,
        metalsByTier: Map<Int, List<String>>,
    ) =
        BundledJson.readArray(path).mapIndexedNotNull { index, element ->
            try {
                val row = element.asJsonObject
                val inputId = row.get("input").asString
                if (
                    !Block.blockRegistry.containsKey(inputId) &&
                        row.get("optional")?.asBoolean == true
                ) {
                    return@mapIndexedNotNull null
                }
                require(Block.blockRegistry.containsKey(inputId)) {
                    "Unknown input block: $inputId"
                }
                val input = Block.blockRegistry.getObject(inputId) as Block
                require(Item.getItemFromBlock(input) != null) {
                    "Input block has no item: $inputId"
                }
                val tier = row.get("minimumTier")?.asBigDecimal?.intValueExact()
                require(tier == null || tier in 0..MAX_METAL_TIER) {
                    "minimumTier must be from 0 to $MAX_METAL_TIER"
                }
                val chances = readChances(row, tier)
                val outputs = resolveOutputs(row, tier?.let(metalsByTier::get).orEmpty())
                if (outputs.isEmpty()) return@mapIndexedNotNull null
                val metadata = row.get("inputMetadata")?.asBigDecimal?.intValueExact() ?: 0
                require(metadata in 0..15) { "Invalid input metadata: $metadata" }
                Input(input, metadata) to Drop(outputs, chances)
            } catch (exception: RuntimeException) {
                throw IllegalArgumentException(
                    "$path, entry ${index + 1}: ${exception.message}",
                    exception,
                )
            }
        }

    private fun readChances(
        row: JsonObject,
        minimumTier: Int?,
    ): Map<MeshTier, Double> {
        val byMesh = row.getAsJsonObject("meshChances")
        if (byMesh == null) {
            val tier = requireNotNull(minimumTier) { "Missing minimumTier" }
            val percent = row.get("percent").asDouble
            require(percent > 0 && percent <= 100) {
                "percent must be greater than zero and at most 100"
            }
            return MeshTier.entries.filter { it.oreTier >= tier }.associateWith { percent }
        }
        require(
            byMesh.entrySet().isNotEmpty() &&
                minimumTier == null &&
                !row.has("percent") &&
                (!row.has("form") || row.has("metal"))
        ) {
            "meshChances requires explicit outputs and replaces minimumTier and percent"
        }
        val overrides =
            byMesh.entrySet().associate { (mesh, chance) ->
                val percent = chance.asDouble
                require(percent > 0 && percent <= 100) {
                    "meshChances percentages must be greater than zero and at most 100"
                }
                MeshTier.valueOf(mesh) to percent
            }
        return buildMap {
            var percent = 0.0
            for (mesh in MeshTier.progression) {
                percent = overrides[mesh] ?: percent
                if (percent > 0) put(mesh, percent)
            }
        }
    }

    private fun resolveOutputs(
        row: JsonObject,
        metals: List<String>,
    ): List<ItemStack> =
        when {
            row.has("form") -> {
                val form = MetalForm.valueOf(row.get("form").asString)
                val outputMetals = row.get("metal")?.asString?.let(::listOf) ?: metals
                outputMetals.mapNotNull { MetalCatalog.candidates(it, form).firstOrNull() }
            }

            row.has("ore") -> {
                val stack = concreteOreStacks(row.get("ore").asString).firstOrNull()
                listOfNotNull(ItemUtil.copyAmount(1, stack))
            }

            else -> {
                val outputId = row.get("output").asString
                val metadata = row.get("metadata")?.asBigDecimal?.intValueExact() ?: 0
                require(metadata in 0..<OreDictionary.WILDCARD_VALUE) {
                    "Invalid metadata: $metadata"
                }
                val item = Item.itemRegistry.getObject(outputId) as? Item
                require(item != null || row.get("optional")?.asBoolean == true) {
                    "Unknown output item: $outputId"
                }
                if (item == null) emptyList() else listOf(ItemStack(item, 1, metadata))
            }
        }

    fun acceptsInput(stack: ItemStack): Boolean {
        val input = resolveInput(stack, compressed = false) ?: return false
        return dropsFor(input).any { drop -> drop.chances.keys.any(MeshTier::isAvailable) }
    }

    fun inputFor(
        stack: ItemStack,
        tier: MeshTier,
        compressed: Boolean = false,
    ): Input? {
        val input = resolveInput(stack, compressed) ?: return null
        return input.takeIf { dropsFor(it).any { drop -> tier in drop.chances } }
    }

    private fun resolveInput(
        stack: ItemStack,
        compressed: Boolean,
    ): Input? {
        if (stack.stackSize <= 0) return null
        return if (compressed) {
            Input(CompressedBlocks.baseFor(stack) ?: return null)
        } else {
            Input(Block.getBlockFromItem(stack.item), stack.itemDamage)
        }
    }

    fun roll(
        input: Input,
        tier: MeshTier,
        random: Random,
        mesh: ItemStack,
        batches: Int = 1,
        emit: (ItemStack) -> Unit,
    ) {
        val fortune = EnchantmentHelper.getEnchantmentLevel(Enchantment.fortune.effectId, mesh)
        val inputDrops = dropsFor(input)
        repeat(batches) { rollBatch(inputDrops, tier, random, fortune).forEach(emit) }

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
                emit(ItemStack(Items.fish, 1, variant))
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
            val chance = drop.chances[tier] ?: continue
            repeat(fortuneMultiplier(random, fortune)) {
                if (chance == 100.0 || random.nextDouble() * 100 < chance) {
                    val output =
                        if (drop.outputs.size == 1) {
                            drop.outputs.first()
                        } else {
                            drop.outputs[random.nextInt(drop.outputs.size)]
                        }
                    addStackCopies(output, output.stackSize)
                }
            }
        }
    }
}
