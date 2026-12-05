package ooen.cribrum

import com.google.gson.JsonArray
import com.google.gson.JsonElement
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
import ooen.concreteOreStacks
import ooen.fortuneMultiplier
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm

internal object SieveRecipes {
    private const val RESOURCE = "/ooen/cribrum/sieve_drops.json"
    private const val METAL_TIERS = "/ooen/cribrum/metal_tiers.json"
    private const val TIER_MULTIPLIER = 1.20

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
                    ?.let {
                        Input(Block.getBlockFromItem(it.item), it.itemDamage)
                    }
        }
    }

    class Drop(
        val outputs: List<ItemStack>,
        minimumMesh: MeshTier,
        percent: Double,
        val requiresWater: Boolean = false,
    ) {
        init {
            require(percent > 0.0 && percent <= 100.0) { "Base drop chance must be in (0, 100]" }
        }

        val chances = buildMap {
            var chance = percent
            for (mesh in MeshTier.progression.dropWhile { it != minimumMesh }) {
                put(mesh, chance)
                chance = (chance * TIER_MULTIPLIER).coerceAtMost(100.0)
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

    fun addDrops(
        input: Input,
        recipes: List<Drop>,
    ) {
        additionalDrops.getOrPut(input, ::mutableListOf).addAll(recipes)
    }

    fun dropsFor(input: Input): List<Drop> {
        val exact = drops[input].orEmpty()
        if (input.metadata == OreDictionary.WILDCARD_VALUE) return exact
        val wildcard = drops[Input(input.block, OreDictionary.WILDCARD_VALUE)]
        return if (wildcard == null) exact else exact + wildcard
    }

    fun load() {
        val metalTiers = buildMap {
            for (element in BundledJson.readArray(METAL_TIERS)) {
                val row = element.asJsonObject
                val tier = MeshTier.valueOf(row.get("minimumMesh").asString)
                for (metal in row.getAsJsonArray("metals")) {
                    require(put(metal.asString, tier) == null) {
                        "$METAL_TIERS: duplicate metal ${metal.asString}"
                    }
                }
            }
        }
        val metalsByTier = MetalCatalog.names().groupBy { metalTiers[it] ?: MeshTier.IRON }
        drops =
            recipeResources
                .flatMap { readSieveDrops(it, BundledJson.readArray(it), metalsByTier) }
                .plus(additionalDrops.flatMap { (input, recipes) -> recipes.map { input to it } })
                .groupBy({ it.first }, { it.second })
    }

    fun acceptsInput(stack: ItemStack, hasWater: Boolean = false): Boolean {
        val input = Input.fromStack(stack) ?: return false
        return dropsFor(input).any { drop ->
            (hasWater || !drop.requiresWater) && drop.chances.keys.any(MeshTier::isAvailable)
        }
    }

    fun inputFor(
        input: Input,
        tier: MeshTier,
        hasWater: Boolean = false,
    ): Input? = input.takeIf {
        dropsFor(it).any { drop -> tier in drop.chances && (hasWater || !drop.requiresWater) }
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

internal fun readSieveDrops(
    path: String,
    entries: JsonArray,
    metalsByTier: Map<MeshTier, List<String>>,
): List<Pair<SieveRecipes.Input, SieveRecipes.Drop>> = entries.mapIndexedNotNull { index, element ->
    try {
        val row = element.asJsonObject
        val inputId = row.requireField("input").asString
        if (!Block.blockRegistry.containsKey(inputId) && row.get("optional")?.asBoolean == true) {
            return@mapIndexedNotNull null
        }
        require(Block.blockRegistry.containsKey(inputId)) { "Unknown input block: $inputId" }
        val input =
            requireNotNull(Block.blockRegistry.getObject(inputId) as? Block) {
                "Invalid input block: $inputId"
            }
        require(Item.getItemFromBlock(input) != null) { "Input block has no item: $inputId" }
        val minimum = MeshTier.valueOf(row.requireField("minimumMesh").asString)
        val percent = row.requireField("percent").asDouble
        val outputs = resolveOutputs(row, metalsByTier[minimum].orEmpty())
        if (outputs.isEmpty()) return@mapIndexedNotNull null
        val metadata = row.get("inputMetadata")?.asBigDecimal?.intValueExact() ?: 0
        require(metadata in 0..15) { "Invalid input metadata: $metadata" }
        SieveRecipes.Input(input, metadata) to
            SieveRecipes.Drop(
                outputs,
                minimum,
                percent,
                row.get("requiresWater")?.asBoolean == true,
            )
    } catch (exception: IllegalArgumentException) {
        throw invalidSieveDrop(path, index, exception)
    } catch (exception: IllegalStateException) {
        throw invalidSieveDrop(path, index, exception)
    } catch (exception: UnsupportedOperationException) {
        throw invalidSieveDrop(path, index, exception)
    } catch (exception: ArithmeticException) {
        throw invalidSieveDrop(path, index, exception)
    }
}

private fun invalidSieveDrop(
    path: String,
    index: Int,
    cause: RuntimeException,
): IllegalArgumentException =
    IllegalArgumentException("$path, entry ${index + 1}: ${cause.message}", cause)

private fun JsonObject.requireField(name: String): JsonElement =
    requireNotNull(get(name)) { "Missing field: $name" }

private fun resolveOutputs(
    row: JsonObject,
    metals: List<String>,
): List<ItemStack> =
    when {
        row.has("form") -> {
            val form = MetalForm.valueOf(row.get("form").asString)
            val outputMetals = row.get("metal")?.asString?.let(::listOf) ?: metals
            val stacks = outputMetals.mapNotNull { MetalCatalog.candidates(it, form).firstOrNull() }
            val fallback = row.get("fallbackOre")?.asString
            stacks.ifEmpty { fallback?.let(::oreOutput).orEmpty() }
        }

        row.has("ore") -> {
            oreOutput(row.get("ore").asString)
        }

        else -> {
            val preferred =
                row.getAsJsonObject("preferredOutput")?.let { candidate ->
                    val id = candidate.requireField("item").asString
                    val item = Item.itemRegistry.getObject(id) as? Item
                    item?.let { ItemStack(it, 1, outputMetadata(candidate)) }
                }
            val outputId = row.requireField("output").asString
            val metadata = outputMetadata(row)
            val item = Item.itemRegistry.getObject(outputId) as? Item
            require(item != null || preferred != null || row.get("optional")?.asBoolean == true) {
                "Unknown output item: $outputId"
            }
            listOfNotNull(preferred ?: item?.let { ItemStack(it, 1, metadata) })
        }
    }

private fun oreOutput(ore: String): List<ItemStack> =
    listOfNotNull(ItemUtil.copyAmount(1, concreteOreStacks(ore).firstOrNull()))

private fun outputMetadata(row: JsonObject): Int {
    val metadata = row.get("metadata")?.asBigDecimal?.intValueExact() ?: 0
    require(metadata in 0..<OreDictionary.WILDCARD_VALUE) { "Invalid metadata: $metadata" }
    return metadata
}
