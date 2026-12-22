package ooen.transmutatio

import java.util.IdentityHashMap
import net.minecraft.block.Block
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.IFluidBlock
import net.minecraftforge.oredict.OreDictionary
import ooen.core.data.Condition
import ooen.core.data.ConditionEvaluator
import ooen.core.data.DataDirectory
import ooen.core.data.DataSource
import ooen.core.data.META_MASK_ALL
import ooen.core.data.RefResolver
import ooen.core.data.StagedRegistry
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextIntExact
import ooen.core.data.firstMeta

private val FLUID_TEMPERATURE_PER_HEAT: Int
    get() = TransmutatioConfig.crucible.fluidTemperaturePerHeat

internal object CrucibleHeat {
    private const val RESOURCE = "/ooen/transmutatio/crucible_heat_sources.json"
    private val recipeResources = mutableListOf(RESOURCE)

    private class OreHeat(
        val oreId: Int,
        val oreName: String,
        val rate: Int,
    )

    private sealed interface HeatEntry {
        val rate: Int

        data class BlockRate(val block: Block, val metadata: Int?, override val rate: Int) :
            HeatEntry

        data class FluidRate(val fluid: String, override val rate: Int) : HeatEntry

        data class OreRate(val ore: String, override val rate: Int) : HeatEntry
    }

    private var blocks = IdentityHashMap<Block, Int>()
    private var blockVariants = IdentityHashMap<Block, IntArray>()
    private var fluids = hashMapOf<String, Int>()
    private var ores = emptyArray<OreHeat>()

    fun addRecipeResource(path: String) {
        if (path !in recipeResources) recipeResources.add(path)
    }

    fun load() {
        val staged = StagedRegistry<HeatEntry>()
        for (source in
            DataDirectory.directorySources("registries/crucible_heat", recipeResources)) {
            readSource(source, staged)
        }
        val nextBlocks = IdentityHashMap<Block, Int>()
        val nextVariants = IdentityHashMap<Block, IntArray>()
        val nextFluids = hashMapOf<String, Int>()
        val nextOres = linkedMapOf<String, Int>()
        for (entry in staged.activeValues()) {
            when (entry) {
                is HeatEntry.BlockRate -> {
                    val meta = entry.metadata
                    if (meta == null) {
                        nextBlocks[entry.block] = entry.rate
                    } else {
                        val table = nextVariants.getOrPut(entry.block) { IntArray(16) }
                        table[meta] = entry.rate
                    }
                }

                is HeatEntry.FluidRate -> {
                    nextFluids[entry.fluid] = entry.rate
                }

                is HeatEntry.OreRate -> {
                    nextOres[entry.ore] = entry.rate
                }
            }
        }
        blocks = nextBlocks
        blockVariants = nextVariants
        fluids = nextFluids
        ores =
            nextOres.entries
                .map { (name, rate) -> OreHeat(OreDictionary.getOreID(name), name, rate) }
                .toTypedArray()
        RefResolver.logMemoryStats(
            "crucible_heat",
            mapOf(
                "blocks" to blocks.size,
                "variants" to blockVariants.size,
                "fluids" to fluids.size,
                "ores" to ores.size,
            ),
        )
    }

    private fun readSource(
        source: DataSource,
        staged: StagedRegistry<HeatEntry>,
    ) {
        StreamingJson.forEachObjectInArray(source) { _, reader ->
            var id: String? = null
            var disabled = false
            var optional = false
            var required: Boolean? = null
            var conditions: List<Condition> = emptyList()
            var rate: Int? = null
            var blockRef: String? = null
            var metadata: Int? = null
            var fluid: String? = null
            var ore: String? = null

            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "id" -> id = reader.nextString()
                    "disabled" -> disabled = reader.nextBoolean()
                    "optional" -> optional = reader.nextBoolean()
                    "required" -> required = reader.nextBoolean()
                    "conditions" -> conditions = ConditionEvaluator.readConditionList(reader)
                    "mbPerTick" -> rate = reader.nextIntExact()
                    "block" -> blockRef = reader.nextString()
                    "metadata" -> metadata = reader.nextIntExact()
                    "fluid" -> fluid = reader.nextString().removePrefix("fluid:")
                    "ore" -> ore = reader.nextString()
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
            val mbPerTick = requireNotNull(rate) { "Missing field: mbPerTick" }
            require(mbPerTick > 0) { "mbPerTick must be positive" }
            require(listOf(blockRef != null, fluid != null, ore != null).count { it } == 1) {
                "Specify one block, fluid, or ore"
            }
            when {
                blockRef != null -> {
                    if (metadata != null) {
                        require(metadata in 0..15) { "Invalid block metadata $metadata" }
                    }
                    val resolved =
                        if ('@' in blockRef || '|' in blockRef || blockRef.startsWith('$')) {
                            RefResolver.resolveBlock(blockRef)
                        } else if (Block.blockRegistry.containsKey(blockRef)) {
                            (Block.blockRegistry.getObject(blockRef) as? Block)?.let {
                                it to META_MASK_ALL
                            }
                        } else {
                            null
                        }
                    if (resolved == null) {
                        if (isOptional) return@forEachObjectInArray
                        throw IllegalArgumentException("Unknown block: $blockRef")
                    }
                    val explicitMeta =
                        metadata
                            ?: if (resolved.second == META_MASK_ALL) null
                            else resolved.second.firstMeta()
                    staged.put(id, HeatEntry.BlockRate(resolved.first, explicitMeta, mbPerTick))
                }

                fluid != null -> {
                    staged.put(id, HeatEntry.FluidRate(fluid, mbPerTick))
                }

                ore != null -> {
                    staged.put(id, HeatEntry.OreRate(ore, mbPerTick))
                }
            }
        }
    }

    fun rate(
        block: Block,
        metadata: Int,
    ): Int {
        if (metadata in 0..15) {
            val variantRate = blockVariants[block]?.get(metadata) ?: 0
            if (variantRate > 0) return variantRate
        }
        return blocks[block]
            ?: fluidRate(block)
            ?: oreRate(block, metadata).takeIf { it > 0 }
            ?: fluidTemperatureRate(block)
    }

    fun sources(): Sequence<Pair<Block, Int>> =
        (blockVariants.entries.asSequence().flatMap { (block, table) ->
                (0..15).asSequence().filter { table[it] > 0 }.map { block to it }
            } +
                blocks.keys.asSequence().mapNotNull { block ->
                    val table = blockVariants[block]
                    (0..15).firstOrNull { table == null || table[it] == 0 }?.let { block to it }
                } +
                fluids.keys.asSequence().mapNotNull { name ->
                    FluidRegistry.getFluid(name)?.block?.let { it to 0 }
                } +
                FluidRegistry.getRegisteredFluids()
                    .values
                    .asSequence()
                    .filter { it.temperature >= FLUID_TEMPERATURE_PER_HEAT }
                    .mapNotNull { it.block?.let { block -> block to 0 } } +
                ores
                    .asSequence()
                    .flatMap { OreDictionary.getOres(it.oreName, false).asSequence() }
                    .map {
                        Block.getBlockFromItem(it.item) to
                            (if (it.itemDamage == OreDictionary.WILDCARD_VALUE) {
                                0
                            } else {
                                it.itemDamage
                            })
                    })
            .distinct()

    private fun fluidRate(block: Block): Int? {
        val fluid = (block as? IFluidBlock)?.fluid ?: FluidRegistry.lookupFluidForBlock(block)
        return fluids[fluid?.name]
    }

    private fun fluidTemperatureRate(block: Block): Int {
        val fluid = (block as? IFluidBlock)?.fluid ?: FluidRegistry.lookupFluidForBlock(block)
        return (fluid?.temperature ?: 0).coerceAtLeast(0) / FLUID_TEMPERATURE_PER_HEAT
    }

    private fun oreRate(
        block: Block,
        metadata: Int,
    ): Int {
        if (ores.isEmpty()) return 0
        val item = Item.getItemFromBlock(block) ?: return 0
        val ids = OreDictionary.getOreIDs(ItemStack(item, 1, metadata))
        if (ids.isEmpty()) return 0
        var best = 0
        for (entry in ores) {
            for (id in ids) {
                if (id == entry.oreId && entry.rate > best) best = entry.rate
            }
        }
        return best
    }
}
