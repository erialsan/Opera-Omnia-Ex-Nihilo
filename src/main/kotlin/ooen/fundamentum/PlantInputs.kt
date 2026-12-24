package ooen.fundamentum

import com.google.gson.stream.JsonReader
import com.gtnewhorizon.gtnhlib.util.ItemUtil
import com.gtnewhorizon.gtnhlib.util.data.ItemId
import java.util.IdentityHashMap
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.core.data.CompactStack
import ooen.core.data.DataDirectory
import ooen.core.data.DataSource
import ooen.core.data.EntryHeader
import ooen.core.data.OreIdSet
import ooen.core.data.RefResolver
import ooen.core.data.StagedRegistry
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextIntExact

internal object PlantInputs {
    private const val RESOURCE = "/ooen/fundamentum/plant_inputs.json"
    private const val COMPOST_RESOURCE = "/ooen/fundamentum/compost_inputs.json"
    private val recipeResources = mutableListOf(RESOURCE)

    private var itemMetas = IdentityHashMap<Item, IntArray>()
    private var oreIds = OreIdSet.EMPTY
    private var oreNames = emptyArray<String>()

    internal class Compost(
        val units: Byte,
        val product: CompactStack?,
    )

    internal class CompostEntry(
        val item: Item,
        val metadata: Int,
        val compost: Compost,
    )

    private var compostOnly = IdentityHashMap<Item, Array<CompostEntry>>()

    internal sealed interface PlantEntry {
        data class ItemMeta(val item: Item, val metadata: Int) : PlantEntry

        data class OreKey(val ore: String) : PlantEntry
    }

    fun addRecipeResource(path: String) {
        if (path !in recipeResources) recipeResources.add(path)
    }

    fun load() {
        val plantStaged = StagedRegistry<PlantEntry>()
        for (source in DataDirectory.directorySources("registries/plant_inputs", recipeResources)) {
            readPlantSource(source, plantStaged)
        }
        compilePlants(plantStaged.activeValues())

        val compostStaged = StagedRegistry<CompostEntry>()
        for (source in
            DataDirectory.directorySources("registries/compost", listOf(COMPOST_RESOURCE))) {
            readCompostSource(source, compostStaged)
        }
        val groupedCompost = IdentityHashMap<Item, LinkedHashMap<Int, CompostEntry>>()
        for (entry in compostStaged.activeValues()) {
            groupedCompost.getOrPut(entry.item, ::linkedMapOf)[entry.metadata] = entry
        }
        val compiledCompost = IdentityHashMap<Item, Array<CompostEntry>>(groupedCompost.size)
        for ((item, byMeta) in groupedCompost) {
            compiledCompost[item] = byMeta.values.toTypedArray()
        }
        compostOnly = compiledCompost
        RefResolver.logMemoryStats(
            "plant_and_compost",
            mapOf(
                "items" to itemMetas.size,
                "ores" to oreNames.size,
                "compost" to compostOnly.size,
            ),
        )
    }

    private fun compilePlants(entries: List<PlantEntry>) {
        val groupedItems = IdentityHashMap<Item, MutableSet<Int>>()
        val collectedOres = linkedSetOf<String>()
        for (entry in entries) {
            when (entry) {
                is PlantEntry.ItemMeta -> {
                    groupedItems.getOrPut(entry.item, ::mutableSetOf).add(entry.metadata)
                }

                is PlantEntry.OreKey -> {
                    collectedOres.add(entry.ore)
                }
            }
        }
        val compiledItems = IdentityHashMap<Item, IntArray>(groupedItems.size)
        for ((item, metas) in groupedItems) {
            compiledItems[item] =
                if (OreDictionary.WILDCARD_VALUE in metas) {
                    intArrayOf(OreDictionary.WILDCARD_VALUE)
                } else {
                    metas.toIntArray().apply { sort() }
                }
        }
        itemMetas = compiledItems
        oreNames = collectedOres.toTypedArray()
        oreIds = OreIdSet.fromNames(collectedOres)
    }

    fun accepts(stack: ItemStack): Boolean {
        val metas = itemMetas[stack.item]
        if (metas != null) {
            if (
                metas.size == 1 && metas[0] == OreDictionary.WILDCARD_VALUE ||
                    metas.binarySearch(stack.itemDamage) >= 0
            ) {
                return true
            }
        }
        return oreIds.matches(stack)
    }

    fun acceptsCompost(stack: ItemStack): Boolean = compostUnits(stack) > 0

    private fun findCompost(stack: ItemStack): Compost? {
        val entries = compostOnly[stack.item] ?: return null
        return entries.firstOrNull { it.metadata == stack.itemDamage }?.compost
            ?: entries.firstOrNull { it.metadata == OreDictionary.WILDCARD_VALUE }?.compost
    }

    fun compostUnits(stack: ItemStack): Int =
        findCompost(stack)?.units?.toInt() ?: if (stack.item === Ash || accepts(stack)) 1 else 0

    fun compostProduct(stack: ItemStack): ItemStack =
        findCompost(stack)?.product?.toItemStack() ?: ItemStack(Blocks.dirt)

    fun compostStacks(): List<ItemStack> =
        stacks() +
            ItemStack(Ash) +
            compostOnly.values.flatMap { entries ->
                entries.map { entry ->
                    val meta =
                        if (entry.metadata == OreDictionary.WILDCARD_VALUE) 0 else entry.metadata
                    ItemStack(entry.item, 1, meta)
                }
            }

    fun stacks(): List<ItemStack> =
        (itemMetas.asSequence().flatMap { (item, metas) ->
                metas.asSequence().map { ItemStack(item, 1, it) }
            } + oreNames.asSequence().flatMap { OreDictionary.getOres(it, false).asSequence() })
            .filterNot(ItemUtil::isStackEmpty)
            .distinctBy { ItemId.createNoCopy(it.item, it.itemDamage, it.tagCompound) }
            .mapNotNull { ItemUtil.copyAmount(1, it) }
            .toList()
}

private fun readPlantSource(
    source: DataSource,
    staged: StagedRegistry<PlantInputs.PlantEntry>,
) {
    StreamingJson.forEachObjectInArray(source) { _, reader ->
        val header = EntryHeader()
        var itemRef: String? = null
        var ore: String? = null
        var metadata: Int? = null
        while (reader.hasNext()) {
            val name = reader.nextName()
            if (header.tryReadField(name, reader)) continue
            when (name) {
                "item" -> itemRef = reader.nextString()
                "ore" -> ore = reader.nextString()
                "metadata" -> metadata = reader.nextIntExact()
                else -> reader.skipValue()
            }
        }
        if (header.disabled) {
            staged.disable(header.id)
            return@forEachObjectInArray
        }
        if (!header.shouldLoad()) return@forEachObjectInArray
        resolvePlantEntry(itemRef, ore, metadata, header.isOptional)?.let {
            staged.put(header.id, it)
        }
    }
}

private fun resolvePlantEntry(
    itemRef: String?,
    ore: String?,
    metadata: Int?,
    isOptional: Boolean,
): PlantInputs.PlantEntry? {
    require((itemRef != null) != (ore != null)) { "Specify one item or ore" }
    return if (itemRef == null) {
        require(metadata == null) { "metadata is only valid with item" }
        PlantInputs.PlantEntry.OreKey(requireNotNull(ore))
    } else {
        require(metadata == null || metadata in 0..<OreDictionary.WILDCARD_VALUE) {
            "Invalid metadata $metadata for $itemRef"
        }
        val ref = if (metadata != null && '@' !in itemRef) "$itemRef@$metadata" else itemRef
        val resolved = RefResolver.resolveItem(ref)
        require(resolved != null || isOptional) { "Unknown item: $itemRef" }
        resolved?.let {
            val meta =
                if (metadata != null || '@' in itemRef) it.metadata
                else OreDictionary.WILDCARD_VALUE
            PlantInputs.PlantEntry.ItemMeta(it.item, meta)
        }
    }
}

private const val MAX_COMPOST_UNITS = 64

private fun readCompostSource(
    source: DataSource,
    staged: StagedRegistry<PlantInputs.CompostEntry>,
) {
    StreamingJson.forEachObjectInArray(source) { _, reader ->
        val (header, entry) = parseCompostRow(reader)
        if (header.disabled) {
            staged.disable(header.id)
            return@forEachObjectInArray
        }
        if (entry != null) staged.put(header.id, entry)
    }
}

private fun parseCompostRow(reader: JsonReader): Pair<EntryHeader, PlantInputs.CompostEntry?> {
    val header = EntryHeader()
    var itemRef: String? = null
    var units = 1
    var outputRef: String? = null
    while (reader.hasNext()) {
        val name = reader.nextName()
        if (header.tryReadField(name, reader)) continue
        when (name) {
            "item" -> itemRef = reader.nextString()
            "units" -> units = reader.nextIntExact()
            "output" -> outputRef = reader.nextString()
            else -> reader.skipValue()
        }
    }
    val entry =
        if (header.shouldLoad()) {
            resolveCompostEntry(header, itemRef, units, outputRef)
        } else {
            null
        }
    return header to entry
}

private fun resolveCompostEntry(
    header: EntryHeader,
    itemRef: String?,
    units: Int,
    outputRef: String?,
): PlantInputs.CompostEntry? {
    val rawItem = requireNotNull(itemRef) { "Missing field: item" }
    val resolvedItem = RefResolver.resolveItem(rawItem)
    require(resolvedItem != null || header.isOptional) { "Unknown compost item: $rawItem" }
    require(units in 1..MAX_COMPOST_UNITS) { "Invalid compost amount for $rawItem" }
    val product = resolveCompostProduct(outputRef, header.isOptional)
    return if (resolvedItem == null || (outputRef != null && product == null)) {
        null
    } else {
        val meta = if ('@' in rawItem) resolvedItem.metadata else OreDictionary.WILDCARD_VALUE
        PlantInputs.CompostEntry(
            resolvedItem.item,
            meta,
            PlantInputs.Compost(units.toByte(), product),
        )
    }
}

private fun resolveCompostProduct(
    outputRef: String?,
    isOptional: Boolean,
): CompactStack? {
    val ref = outputRef ?: return null
    val resolved = RefResolver.resolveItem(ref)
    require(resolved != null || isOptional) { "Unknown compost product: $ref" }
    return resolved
}
