package ooen.transmutatio

import com.google.gson.stream.JsonReader
import com.gtnewhorizon.gtnhlib.util.ItemUtil
import com.gtnewhorizon.gtnhlib.util.data.BlockMeta
import com.gtnewhorizon.gtnhlib.util.data.ImmutableBlockMeta
import java.util.IdentityHashMap
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.IFluidBlock
import net.minecraftforge.oredict.OreDictionary
import ooen.core.data.DataDirectory
import ooen.core.data.DataSource
import ooen.core.data.EntryHeader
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

    internal sealed interface HeatEntry {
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
            readHeatSource(source, staged)
        }
        compileHeatEntries(staged.activeValues())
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

    private fun compileHeatEntries(active: List<HeatEntry>) {
        val nextBlocks = IdentityHashMap<Block, Int>()
        val nextVariants = IdentityHashMap<Block, IntArray>()
        val nextFluids = hashMapOf<String, Int>()
        val nextOres = linkedMapOf<String, Int>()
        for (entry in active) {
            when (entry) {
                is HeatEntry.BlockRate -> {
                    val meta = entry.metadata
                    if (meta == null) {
                        nextBlocks[entry.block] = entry.rate
                    } else {
                        nextVariants.getOrPut(entry.block) { IntArray(16) }[meta] = entry.rate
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

    fun sources(): Sequence<ImmutableBlockMeta> =
        (blockVariants.entries.asSequence().flatMap { (block, table) ->
                (0..15).asSequence().filter { table[it] > 0 }.map { BlockMeta(block, it) }
            } +
                blocks.keys.asSequence().mapNotNull { block ->
                    val table = blockVariants[block]
                    (0..15)
                        .firstOrNull { table == null || table[it] == 0 }
                        ?.let { BlockMeta(block, it) }
                } +
                fluids.keys.asSequence().mapNotNull { name ->
                    FluidRegistry.getFluid(name)?.block?.let { BlockMeta(it, 0) }
                } +
                FluidRegistry.getRegisteredFluids()
                    .values
                    .asSequence()
                    .filter { it.temperature >= FLUID_TEMPERATURE_PER_HEAT }
                    .mapNotNull { it.block?.let { block -> BlockMeta(block, 0) } } +
                ores
                    .asSequence()
                    .flatMap { OreDictionary.getOres(it.oreName, false).asSequence() }
                    .filterNot(ItemUtil::isStackInvalid)
                    .mapNotNull { stack ->
                        val block = Block.getBlockFromItem(stack.item)
                        if (block === Blocks.air) {
                            null
                        } else {
                            BlockMeta(
                                block,
                                if (stack.itemDamage == OreDictionary.WILDCARD_VALUE) {
                                    0
                                } else {
                                    stack.itemDamage
                                },
                            )
                        }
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
            if (ids.any { it == entry.oreId } && entry.rate > best) best = entry.rate
        }
        return best
    }
}

private class HeatRow {
    val header = EntryHeader()
    var rate: Int? = null
    var blockRef: String? = null
    var metadata: Int? = null
    var fluid: String? = null
    var ore: String? = null

    fun readField(
        name: String,
        reader: JsonReader,
    ) {
        if (header.tryReadField(name, reader)) return
        when (name) {
            "mbPerTick" -> rate = reader.nextIntExact()
            "block" -> blockRef = reader.nextString()
            "metadata" -> metadata = reader.nextIntExact()
            "fluid" -> fluid = reader.nextString().removePrefix("fluid:")
            "ore" -> ore = reader.nextString()
            else -> reader.skipValue()
        }
    }
}

private fun readHeatSource(
    source: DataSource,
    staged: StagedRegistry<CrucibleHeat.HeatEntry>,
) {
    StreamingJson.forEachObjectInArray(source) { _, reader ->
        val row = HeatRow()
        while (reader.hasNext()) row.readField(reader.nextName(), reader)
        if (row.header.disabled) {
            staged.disable(row.header.id)
            return@forEachObjectInArray
        }
        if (!row.header.shouldLoad()) return@forEachObjectInArray
        resolveHeatRow(row)?.let { staged.put(row.header.id, it) }
    }
}

private fun resolveHeatRow(row: HeatRow): CrucibleHeat.HeatEntry? {
    val mbPerTick = requireNotNull(row.rate) { "Missing field: mbPerTick" }
    require(mbPerTick > 0) { "mbPerTick must be positive" }
    require(listOf(row.blockRef != null, row.fluid != null, row.ore != null).count { it } == 1) {
        "Specify one block, fluid, or ore"
    }
    return when {
        row.blockRef != null -> {
            resolveHeatBlock(
                requireNotNull(row.blockRef),
                row.metadata,
                mbPerTick,
                row.header.isOptional,
            )
        }

        row.fluid != null -> {
            CrucibleHeat.HeatEntry.FluidRate(requireNotNull(row.fluid), mbPerTick)
        }

        else -> {
            CrucibleHeat.HeatEntry.OreRate(requireNotNull(row.ore), mbPerTick)
        }
    }
}

private fun resolveHeatBlock(
    blockRef: String,
    metadata: Int?,
    mbPerTick: Int,
    isOptional: Boolean,
): CrucibleHeat.HeatEntry? {
    require(metadata == null || metadata in 0..15) { "Invalid block metadata $metadata" }
    val resolved =
        if ('@' in blockRef || '|' in blockRef || blockRef.startsWith('$')) {
            RefResolver.resolveBlock(blockRef)
        } else if (Block.blockRegistry.containsKey(blockRef)) {
            (Block.blockRegistry.getObject(blockRef) as? Block)?.let { it to META_MASK_ALL }
        } else {
            null
        }
    if (resolved == null) {
        require(isOptional) { "Unknown block: $blockRef" }
        return null
    }
    val explicitMeta =
        metadata ?: if (resolved.second == META_MASK_ALL) null else resolved.second.firstMeta()
    return CrucibleHeat.HeatEntry.BlockRate(resolved.first, explicitMeta, mbPerTick)
}
