package ooen.cribrum

import com.google.gson.JsonObject
import com.gtnewhorizon.gtnhlib.util.ItemUtil
import java.util.Random
import net.minecraft.block.Block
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

    data class Input(val block: Block, val metadata: Int = 0)

    class Drop(val outputs: List<ItemStack>, val chances: Map<MeshTier, Double>)

    private val recipeResources = mutableListOf(RESOURCE)
    private lateinit var drops: Map<Input, List<Drop>>

    fun entries(): Map<Input, List<Drop>> = drops

    fun addRecipeResource(path: String) {
        recipeResources.add(path)
    }

    fun load() {
        val metalTiers = buildMap {
            for (element in BundledJson.readArray(METAL_TIERS)) {
                val row = element.asJsonObject
                val tier = row.get("tier").asBigDecimal.intValueExact()
                require(tier in 1..4) { "$METAL_TIERS: tier must be from 1 to 4" }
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
                .groupBy({ it.first }, { it.second })
    }

    private fun readDrops(path: String, metalsByTier: Map<Int, List<String>>) =
        BundledJson.readArray(path).mapIndexedNotNull { index, element ->
            try {
                val row = element.asJsonObject
                val inputId = row.get("input").asString
                require(Block.blockRegistry.containsKey(inputId)) {
                    "Unknown input block: $inputId"
                }
                val input = Block.blockRegistry.getObject(inputId) as Block
                require(Item.getItemFromBlock(input) != null) {
                    "Input block has no item: $inputId"
                }
                val tier = row.get("minimumTier")?.asBigDecimal?.intValueExact()
                require(tier == null || tier in 0..4) { "minimumTier must be from 0 to 4" }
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

    private fun readChances(row: JsonObject, minimumTier: Int?): Map<MeshTier, Double> {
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
            for (mesh in MeshTier.entries) {
                percent = overrides[mesh] ?: percent
                if (percent > 0) put(mesh, percent)
            }
        }
    }

    private fun resolveOutputs(row: JsonObject, metals: List<String>): List<ItemStack> =
        when {
            row.has("form") -> {
                val form = MetalForm.valueOf(row.get("form").asString)
                val outputMetals = row.get("metal")?.asString?.let(::listOf) ?: metals
                outputMetals.mapNotNull { MetalCatalog.candidates(it, form).firstOrNull() }
            }
            row.has("ore") -> {
                val stack = concreteOreStacks(row.get("ore").asString).firstOrNull()
                val fallback = row.get("fallbackItem")?.asString
                val item = fallback?.let { Item.itemRegistry.getObject(it) as? Item }
                listOfNotNull(ItemUtil.copyAmount(1, stack) ?: item?.let(::ItemStack))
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

    // Industria uses the same drop table for its existing metadata-zero inputs.
    fun inputFor(stack: ItemStack, tier: MeshTier, compressed: Boolean): Block? =
        manualInput(stack, tier, compressed)?.takeIf { it.metadata == 0 }?.block

    fun manualInput(stack: ItemStack, tier: MeshTier, compressed: Boolean): Input? {
        if (stack.stackSize <= 0) return null
        val input =
            if (compressed) Input(CompressedBlocks.baseFor(stack) ?: return null)
            else Input(Block.getBlockFromItem(stack.item), stack.itemDamage)
        return input.takeIf { drops[it].orEmpty().any { drop -> tier in drop.chances } }
    }

    fun roll(input: Block, tier: MeshTier, random: Random, fortune: Int = 0): List<ItemStack> =
        roll(Input(input), tier, random, fortune, false)

    fun rollManually(input: Input, tier: MeshTier, random: Random, fortune: Int): List<ItemStack> =
        roll(input, tier, random, fortune, true)

    private fun roll(
        input: Input,
        tier: MeshTier,
        random: Random,
        fortune: Int,
        repeatChance: Boolean,
    ): List<ItemStack> = buildList {
        for (drop in drops[input].orEmpty()) {
            val chance = drop.chances[tier] ?: continue
            val rolls = if (repeatChance) fortuneMultiplier(random, fortune) else 1
            repeat(rolls) {
                if (chance == 100.0 || random.nextDouble() * 100 < chance) {
                    val output =
                        if (drop.outputs.size == 1) drop.outputs.first()
                        else drop.outputs[random.nextInt(drop.outputs.size)]
                    val count = if (repeatChance) 1 else fortuneMultiplier(random, fortune)
                    addStackCopies(output, output.stackSize * count)
                }
            }
        }
    }
}
