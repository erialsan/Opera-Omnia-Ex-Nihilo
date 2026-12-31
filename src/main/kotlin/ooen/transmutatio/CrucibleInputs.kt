package ooen.transmutatio

import com.google.gson.stream.JsonReader
import com.gtnewhorizon.gtnhlib.util.ItemUtil
import com.gtnewhorizon.gtnhlib.util.data.ItemId
import java.util.IdentityHashMap
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.oredict.OreDictionary
import ooen.core.data.CompactStack
import ooen.core.data.DataDirectory
import ooen.core.data.EntryHeader
import ooen.core.data.RefResolver
import ooen.core.data.StagedRow
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextIntExact
import ooen.core.data.StreamingJson.nextStringList
import ooen.materia.MateriaOreItems
import ooen.materia.MetalCatalog

private const val UNSIGNED_SHORT_MASK = 0xFFFF

internal object CrucibleInputs {
    private const val MILLIBUCKETS_PER_INGOT = 144
    val ORE_BLOCK_MELT_AMOUNT: Int
        get() = TransmutatioConfig.crucible.oreBlockMeltAmount

    private class ItemMelt(
        val meta: Short,
        val fluid: Fluid,
        val amount: Int,
    )

    private class OreMelt(
        val oreId: Int,
        val oreName: String,
        val fluid: Fluid,
        val amount: Int,
    )

    internal data class StagedInput(
        val item: Item?,
        val metadata: Int,
        val ore: String?,
        val fluid: Fluid,
        val amount: Int,
    )

    private var byItem = IdentityHashMap<Item, Array<ItemMelt>>()
    private var byOre = emptyArray<OreMelt>()
    private var producedFluids = IdentityHashMap<Fluid, Boolean>()
    private var metalFluids = emptyMap<String, Fluid>()

    fun load() {
        val staged =
            StreamingJson.loadStaged(
                DataDirectory.directorySources("registries/crucible_melting")
            ) {
                MeltRow()
            }
        val aliases = readMetalFluidAliases()
        metalFluids = resolveMetalFluids(aliases)
        compileInputs(staged.activeValues())
        RefResolver.logMemoryStats(
            "crucible_melting",
            mapOf("items" to byItem.size, "ores" to byOre.size),
        )
    }

    private fun compileInputs(active: List<StagedInput>) {
        val itemMap = IdentityHashMap<Item, MutableList<ItemMelt>>()
        val oreList = mutableListOf<OreMelt>()
        val fluids = IdentityHashMap<Fluid, Boolean>()
        for (entry in active) {
            fluids[entry.fluid] = true
            entry.item?.let { item ->
                itemMap
                    .getOrPut(item, ::mutableListOf)
                    .add(ItemMelt(entry.metadata.toShort(), entry.fluid, entry.amount))
            }
            entry.ore?.let { ore ->
                oreList.add(OreMelt(OreDictionary.getOreID(ore), ore, entry.fluid, entry.amount))
            }
        }
        val meltAmount = ORE_BLOCK_MELT_AMOUNT
        for ((metal, fluid) in metalFluids) {
            fluids[fluid] = true
            for ((_, ore) in MateriaOreItems.forms) {
                val key = ore.oreKey(metal)
                oreList.add(OreMelt(OreDictionary.getOreID(key), key, fluid, meltAmount))
            }
        }
        val compiledItems = IdentityHashMap<Item, Array<ItemMelt>>(itemMap.size)
        for ((item, list) in itemMap) compiledItems[item] = list.toTypedArray()
        byItem = compiledItems
        byOre = oreList.toTypedArray()
        producedFluids = fluids
    }

    fun metalOutput(metal: String): FluidStack? =
        metalFluids[metal]?.let { FluidStack(it, MILLIBUCKETS_PER_INGOT) }

    fun produces(fluid: Fluid): Boolean =
        fluid === FluidRegistry.LAVA || producedFluids.containsKey(fluid)

    fun stacks(): Sequence<ItemStack> =
        (byItem.entries.asSequence().flatMap { (item, melts) ->
                melts.asSequence().map {
                    ItemStack(item, 1, it.meta.toInt() and UNSIGNED_SHORT_MASK)
                }
            } +
                byOre.asSequence().flatMap {
                    OreDictionary.getOres(it.oreName, false).asSequence()
                })
            .filterNot(ItemUtil::isStackInvalid)
            .distinctBy { ItemId.createNoCopy(it.item, it.itemDamage, it.tagCompound) }

    fun output(stack: ItemStack): FluidStack? = matchItemMelt(stack) ?: matchOreMelt(stack)

    private fun matchItemMelt(stack: ItemStack): FluidStack? =
        byItem[stack.item]
            ?.firstOrNull { melt ->
                val meta = melt.meta.toInt() and UNSIGNED_SHORT_MASK
                meta == OreDictionary.WILDCARD_VALUE || meta == stack.itemDamage
            }
            ?.let { FluidStack(it.fluid, it.amount) }

    private fun matchOreMelt(stack: ItemStack): FluidStack? {
        if (byOre.isEmpty()) return null
        val ids = OreDictionary.getOreIDs(stack)
        if (ids.isEmpty()) return null
        return byOre
            .firstOrNull { melt -> ids.any { it == melt.oreId } }
            ?.let { FluidStack(it.fluid, it.amount) }
    }
}

private class MeltRow : StagedRow<CrucibleInputs.StagedInput> {
    override val header = EntryHeader()
    var itemRef: String? = null
    var ore: String? = null
    var metadata: Int? = null
    var fluidName = "lava"
    var fallbackFluids: List<String> = emptyList()
    var amount: Int? = null

    override fun readField(
        name: String,
        reader: JsonReader,
    ) {
        when (name) {
            "item" -> itemRef = reader.nextString()
            "ore" -> ore = reader.nextString()
            "metadata" -> metadata = reader.nextIntExact()
            "fluid" -> fluidName = reader.nextString()
            "fallbackFluids" -> fallbackFluids = reader.nextStringList()
            "millibuckets" -> amount = reader.nextIntExact()
            else -> reader.skipValue()
        }
    }

    override fun resolve(location: String): CrucibleInputs.StagedInput? = resolveMeltRow(this)
}

private fun resolveMeltRow(row: MeltRow): CrucibleInputs.StagedInput? {
    val mb = requireNotNull(row.amount) { "Missing field: millibuckets" }
    require(mb in 1..PORCELAIN_CRUCIBLE_CAPACITY) { "Invalid millibuckets $mb" }
    require(row.metadata == null || row.metadata in 0..<OreDictionary.WILDCARD_VALUE) {
        "Invalid metadata ${row.metadata}"
    }
    val resolvedItem = resolveMeltItem(row)
    require(resolvedItem != null || row.ore != null || row.header.isOptional) {
        "Missing item or ore"
    }
    val fluid = if (resolvedItem == null && row.ore == null) null else resolveMeltFluid(row)
    return fluid?.let {
        CrucibleInputs.StagedInput(
            item = resolvedItem?.item,
            metadata = resolvedItem?.metadata ?: (row.metadata ?: 0),
            ore = row.ore,
            fluid = it,
            amount = mb,
        )
    }
}

private fun resolveMeltItem(row: MeltRow): CompactStack? {
    val ref = row.itemRef ?: return null
    return RefResolver.resolveItem(RefResolver.withMetadata(ref, row.metadata)).also {
        require(it != null || row.header.isOptional) { "Unknown item: $ref" }
    }
}

private fun resolveMeltFluid(row: MeltRow): Fluid? {
    val fluidExpr =
        if (row.fallbackFluids.isEmpty()) row.fluidName
        else (listOf(row.fluidName) + row.fallbackFluids).joinToString(" | ")
    return RefResolver.resolveFluid(fluidExpr).also {
        require(it != null || row.header.isOptional) { "Unknown fluid: ${row.fluidName}" }
    }
}

private fun readMetalFluidAliases(): Map<String, List<String>> {
    val result = hashMapOf<String, List<String>>()
    for (source in DataDirectory.directorySources("registries/molten_fluid_aliases")) {
        StreamingJson.forEachObjectInArray(source) { _, reader ->
            var metal: String? = null
            var fluids: List<String> = emptyList()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "metal" -> metal = reader.nextString()
                    "fluids" -> fluids = reader.nextStringList()
                    else -> reader.skipValue()
                }
            }
            if (metal != null) result[metal] = fluids
        }
    }
    return result
}

private fun resolveMetalFluids(aliases: Map<String, List<String>>): Map<String, Fluid> =
    MetalCatalog.names()
        .mapNotNull { metal ->
            val name = metal.lowercase()
            val fluid =
                (listOf("$name.molten", "molten.$name") + aliases[metal].orEmpty())
                    .firstNotNullOfOrNull(FluidRegistry::getFluid) ?: return@mapNotNull null
            metal to fluid
        }
        .toMap()
