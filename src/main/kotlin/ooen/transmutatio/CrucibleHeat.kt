package ooen.transmutatio

import net.minecraft.block.Block
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.IFluidBlock
import net.minecraftforge.oredict.OreDictionary
import ooen.BundledJson

internal object CrucibleHeat {
    private const val RESOURCE = "/ooen/transmutatio/crucible_heat_sources.json"
    private val blocks = mutableMapOf<Block, Int>()
    private val blockVariants = mutableMapOf<Pair<Block, Int>, Int>()
    private val fluids = mutableMapOf<String, Int>()
    private val ores = mutableMapOf<String, Int>()

    fun load() {
        for (element in BundledJson.readArray(RESOURCE)) {
            val row = element.asJsonObject
            val rate = row.get("mbPerTick").asBigDecimal.intValueExact()
            require(rate > 0) { "$RESOURCE: mbPerTick must be positive" }
            require(listOf("block", "fluid", "ore").count(row::has) == 1) {
                "$RESOURCE: specify one block, fluid, or ore"
            }
            if (row.has("block")) {
                val id = row.get("block").asString
                if (!Block.blockRegistry.containsKey(id) && row.get("optional")?.asBoolean == true)
                    continue
                require(Block.blockRegistry.containsKey(id)) { "$RESOURCE: unknown block $id" }
                val block = Block.blockRegistry.getObject(id) as Block
                val metadata = row.get("metadata")?.asBigDecimal?.intValueExact()
                val previous =
                    if (metadata == null) blocks.put(block, rate)
                    else {
                        require(metadata in 0..15) { "$RESOURCE: invalid block metadata $metadata" }
                        blockVariants.put(block to metadata, rate)
                    }
                require(previous == null) { "$RESOURCE: duplicate block $id metadata $metadata" }
            } else if (row.has("fluid")) {
                val fluid = row.get("fluid").asString
                require(fluids.put(fluid, rate) == null) { "$RESOURCE: duplicate fluid $fluid" }
            } else {
                val ore = row.get("ore").asString
                require(ores.put(ore, rate) == null) { "$RESOURCE: duplicate ore $ore" }
            }
        }
    }

    fun rate(block: Block, metadata: Int): Int {
        blockVariants[block to metadata]?.let {
            return it
        }
        blocks[block]?.let {
            return it
        }
        val fluid = (block as? IFluidBlock)?.fluid ?: FluidRegistry.lookupFluidForBlock(block)
        fluids[fluid?.name]?.let {
            return it
        }
        val item = Item.getItemFromBlock(block) ?: return 0
        return OreDictionary.getOreIDs(ItemStack(item, 1, metadata)).maxOfOrNull { id ->
            ores[OreDictionary.getOreName(id)] ?: 0
        } ?: 0
    }
}
