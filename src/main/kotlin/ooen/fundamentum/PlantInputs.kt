package ooen.fundamentum

import com.gtnewhorizon.gtnhlib.util.ItemUtil
import com.gtnewhorizon.gtnhlib.util.data.ItemId
import java.util.IdentityHashMap
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.core.data.CompactStack
import ooen.core.data.Condition
import ooen.core.data.ConditionEvaluator
import ooen.core.data.DataDirectory
import ooen.core.data.DataSource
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

    private class Compost(
        val units: Byte,
        val product: CompactStack?,
    )

    private var compostOnly = IdentityHashMap<Item, Compost>()

    private sealed interface PlantEntry {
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
        val groupedItems = IdentityHashMap<Item, MutableSet<Int>>()
        val collectedOres = linkedSetOf<String>()
        for (entry in plantStaged.activeValues()) {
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

        val compostStaged = StagedRegistry<Pair<Item, Compost>>()
        for (source in
            DataDirectory.directorySources("registries/compost", listOf(COMPOST_RESOURCE))) {
            readCompostSource(source, compostStaged)
        }
        val compiledCompost = IdentityHashMap<Item, Compost>()
        for ((item, compost) in compostStaged.activeValues()) compiledCompost[item] = compost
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

    private fun readPlantSource(
        source: DataSource,
        staged: StagedRegistry<PlantEntry>,
    ) {
        StreamingJson.forEachObjectInArray(source) { _, reader ->
            var id: String? = null
            var disabled = false
            var optional = false
            var required: Boolean? = null
            var conditions: List<Condition> = emptyList()
            var itemRef: String? = null
            var ore: String? = null
            var metadata: Int? = null
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "id" -> id = reader.nextString()
                    "disabled" -> disabled = reader.nextBoolean()
                    "optional" -> optional = reader.nextBoolean()
                    "required" -> required = reader.nextBoolean()
                    "conditions" -> conditions = ConditionEvaluator.readConditionList(reader)
                    "item" -> itemRef = reader.nextString()
                    "ore" -> ore = reader.nextString()
                    "metadata" -> metadata = reader.nextIntExact()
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
            require((itemRef != null) != (ore != null)) { "Specify one item or ore" }
            if (itemRef != null) {
                if (metadata != null) {
                    require(metadata in 0..<OreDictionary.WILDCARD_VALUE) {
                        "Invalid metadata $metadata for $itemRef"
                    }
                }
                val resolved =
                    RefResolver.resolveItem(
                        if (metadata != null && '@' !in itemRef) "$itemRef@$metadata" else itemRef
                    )
                if (resolved == null) {
                    if (isOptional) return@forEachObjectInArray
                    throw IllegalArgumentException("Unknown item: $itemRef")
                }
                val resolvedMeta =
                    if (metadata != null || '@' in itemRef) {
                        resolved.metadata
                    } else {
                        OreDictionary.WILDCARD_VALUE
                    }
                staged.put(id, PlantEntry.ItemMeta(resolved.item, resolvedMeta))
            } else {
                require(metadata == null) { "metadata is only valid with item" }
                staged.put(id, PlantEntry.OreKey(requireNotNull(ore)))
            }
        }
    }

    private fun readCompostSource(
        source: DataSource,
        staged: StagedRegistry<Pair<Item, Compost>>,
    ) {
        StreamingJson.forEachObjectInArray(source) { _, reader ->
            var id: String? = null
            var disabled = false
            var optional = false
            var required: Boolean? = null
            var conditions: List<Condition> = emptyList()
            var itemRef: String? = null
            var units = 1
            var outputRef: String? = null
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "id" -> id = reader.nextString()
                    "disabled" -> disabled = reader.nextBoolean()
                    "optional" -> optional = reader.nextBoolean()
                    "required" -> required = reader.nextBoolean()
                    "conditions" -> conditions = ConditionEvaluator.readConditionList(reader)
                    "item" -> itemRef = reader.nextString()
                    "units" -> units = reader.nextIntExact()
                    "output" -> outputRef = reader.nextString()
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
            val rawItem = requireNotNull(itemRef) { "Missing field: item" }
            val resolvedItem = RefResolver.resolveItem(rawItem)
            if (resolvedItem == null) {
                if (isOptional) return@forEachObjectInArray
                throw IllegalArgumentException("Unknown compost item: $rawItem")
            }
            require(units in 1..COMPOST_CAPACITY) { "Invalid compost amount for $rawItem" }
            val product = outputRef?.let { out ->
                RefResolver.resolveItem(out)
                    ?: if (isOptional) return@forEachObjectInArray
                    else throw IllegalArgumentException("Unknown compost product: $out")
            }
            staged.put(id, resolvedItem.item to Compost(units.toByte(), product))
        }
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

    fun compostUnits(stack: ItemStack): Int =
        compostOnly[stack.item]?.units?.toInt()
            ?: if (stack.item === Ash || accepts(stack)) 1 else 0

    fun compostProduct(stack: ItemStack): ItemStack =
        compostOnly[stack.item]?.product?.toItemStack() ?: ItemStack(Blocks.dirt)

    fun compostStacks(): List<ItemStack> =
        stacks() + ItemStack(Ash) + compostOnly.keys.map(::ItemStack)

    fun stacks(): List<ItemStack> =
        (itemMetas.asSequence().flatMap { (item, metas) ->
                metas.asSequence().map { ItemStack(item, 1, it) }
            } + oreNames.asSequence().flatMap { OreDictionary.getOres(it, false).asSequence() })
            .filterNot(ItemUtil::isStackEmpty)
            .distinctBy { ItemId.createNoCopy(it.item, it.itemDamage, it.tagCompound) }
            .mapNotNull { ItemUtil.copyAmount(1, it) }
            .toList()
}
