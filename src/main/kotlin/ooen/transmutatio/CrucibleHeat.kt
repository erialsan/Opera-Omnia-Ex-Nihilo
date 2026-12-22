package ooen.transmutatio

import net.minecraft.block.Block
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.IFluidBlock
import net.minecraftforge.oredict.OreDictionary
import ooen.core.BundledJson

private val FLUID_TEMPERATURE_PER_HEAT: Int
    get() = TransmutatioConfig.crucible.fluidTemperaturePerHeat

internal object CrucibleHeat {
    private const val RESOURCE = "/ooen/transmutatio/crucible_heat_sources.json"
    private val recipeResources = mutableListOf(RESOURCE)
    private val blocks = mutableMapOf<Block, Int>()
    private val blockVariants = mutableMapOf<Pair<Block, Int>, Int>()
    private val fluids = mutableMapOf<String, Int>()
    private val ores = mutableMapOf<String, Int>()

    fun addRecipeResource(path: String) {
        recipeResources.add(path)
    }

    fun load() {
        blocks.clear()
        blockVariants.clear()
        fluids.clear()
        ores.clear()
        recipeResources.forEach(::readSources)
    }

    private fun readSources(path: String) {
        for (element in BundledJson.readArray(path)) {
            val row = element.asJsonObject
            val rate = row.get("mbPerTick").asBigDecimal.intValueExact()
            require(rate > 0) { "$path: mbPerTick must be positive" }
            require(listOf("block", "fluid", "ore").count(row::has) == 1) {
                "$path: specify one block, fluid, or ore"
            }
            if (row.has("block")) {
                val id = row.get("block").asString
                if (
                    !Block.blockRegistry.containsKey(id) && row.get("optional")?.asBoolean == true
                ) {
                    continue
                }
                require(Block.blockRegistry.containsKey(id)) { "$path: unknown block $id" }
                val block = Block.blockRegistry.getObject(id) as Block
                val metadata = row.get("metadata")?.asBigDecimal?.intValueExact()
                val previous =
                    if (metadata == null) {
                        blocks.put(block, rate)
                    } else {
                        require(metadata in 0..15) { "$path: invalid block metadata $metadata" }
                        blockVariants.put(block to metadata, rate)
                    }
                require(previous == null) { "$path: duplicate block $id metadata $metadata" }
            } else if (row.has("fluid")) {
                val fluid = row.get("fluid").asString
                require(fluids.put(fluid, rate) == null) { "$path: duplicate fluid $fluid" }
            } else {
                val ore = row.get("ore").asString
                require(ores.put(ore, rate) == null) { "$path: duplicate ore $ore" }
            }
        }
    }

    fun rate(
        block: Block,
        metadata: Int,
    ): Int =
        blockVariants[block to metadata]
            ?: blocks[block]
            ?: fluidRate(block)
            ?: oreRate(block, metadata).takeIf { it > 0 }
            ?: fluidTemperatureRate(block)

    fun sources(): Sequence<Pair<Block, Int>> =
        (blockVariants.keys.asSequence() +
                blocks.keys.asSequence().mapNotNull { block ->
                    (0..15).firstOrNull { block to it !in blockVariants }?.let { block to it }
                } +
                fluids.keys.asSequence().mapNotNull { name ->
                    FluidRegistry.getFluid(name)?.block?.let { it to 0 }
                } +
                FluidRegistry.getRegisteredFluids()
                    .values
                    .asSequence()
                    .filter { it.temperature >= FLUID_TEMPERATURE_PER_HEAT }
                    .mapNotNull { it.block?.let { block -> block to 0 } } +
                ores.keys
                    .asSequence()
                    .flatMap { OreDictionary.getOres(it, false).asSequence() }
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
        val item = Item.getItemFromBlock(block) ?: return 0
        return OreDictionary.getOreIDs(ItemStack(item, 1, metadata)).maxOfOrNull { id ->
            ores[OreDictionary.getOreName(id)] ?: 0
        } ?: 0
    }
}
