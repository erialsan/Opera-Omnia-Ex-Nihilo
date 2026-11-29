package ooen.cribrum

import com.google.gson.JsonObject
import com.gtnewhorizon.gtnhlib.util.ItemUtil
import java.util.Random
import net.minecraft.block.Block
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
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

internal fun sieveWorkPerStroke(mesh: ItemStack): Int {
    val efficiency =
        EnchantmentHelper.getEnchantmentLevel(Enchantment.efficiency.effectId, mesh)
            .coerceIn(0, Enchantment.efficiency.maxLevel)
    return 10 + 5 * efficiency
}

internal object SieveRecipes {
    private const val RESOURCE = "/ooen/cribrum/sieve_drops.json"
    private const val METAL_TIERS = "/ooen/cribrum/metal_tiers.json"
    private const val DEFAULT_METAL_TIER = 2

    class Drop(val outputs: List<ItemStack>, val chances: Map<MeshTier, Int>)

    private val recipeResources = mutableListOf(RESOURCE)
    private lateinit var drops: Map<Block, List<Drop>>

    fun entries(): Map<Block, List<Drop>> = drops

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
                input to Drop(outputs, chances)
            } catch (exception: RuntimeException) {
                throw IllegalArgumentException(
                    "$path, entry ${index + 1}: ${exception.message}",
                    exception,
                )
            }
        }

    private fun readChances(row: JsonObject, minimumTier: Int?): Map<MeshTier, Int> {
        val byMesh = row.getAsJsonObject("meshChances")
        if (byMesh == null) {
            val tier = requireNotNull(minimumTier) { "Missing minimumTier" }
            val percent = row.get("percent").asBigDecimal.intValueExact()
            require(percent in 1..100) { "percent must be from 1 to 100" }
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
                val percent = chance.asBigDecimal.intValueExact()
                require(percent in 1..100) { "meshChances percentages must be from 1 to 100" }
                MeshTier.valueOf(mesh) to percent
            }
        return buildMap {
            var percent = 0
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
                val item =
                    requireNotNull(Item.itemRegistry.getObject(outputId) as? Item) {
                        "Unknown output item: $outputId"
                    }
                val metadata = row.get("metadata")?.asBigDecimal?.intValueExact() ?: 0
                require(metadata in 0..<OreDictionary.WILDCARD_VALUE) {
                    "Invalid metadata: $metadata"
                }
                listOf(ItemStack(item, 1, metadata))
            }
        }

    fun inputFor(stack: ItemStack, tier: MeshTier, compressed: Boolean): Block? {
        if (stack.stackSize <= 0) return null
        val block =
            if (compressed) CompressedBlocks.baseFor(stack) ?: return null
            else {
                if (stack.itemDamage != 0) return null
                Block.getBlockFromItem(stack.item)
            }
        return block.takeIf { drops[it].orEmpty().any { drop -> tier in drop.chances } }
    }

    fun roll(input: Block, tier: MeshTier, random: Random, fortune: Int = 0): List<ItemStack> =
        buildList {
            for (drop in drops[input].orEmpty()) {
                val chance = drop.chances[tier] ?: continue
                if (chance == 100 || random.nextInt(100) < chance) {
                    val outputs = drop.outputs
                    val output =
                        if (outputs.size == 1) outputs.first()
                        else outputs[random.nextInt(outputs.size)]
                    addStackCopies(output, output.stackSize * fortuneMultiplier(random, fortune))
                }
            }
        }
}
