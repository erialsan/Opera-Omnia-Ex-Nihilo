package ooen.transmutatio

import com.gtnewhorizon.gtnhlib.util.ItemUtil
import com.gtnewhorizon.gtnhlib.util.data.ItemId
import java.util.IdentityHashMap
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.oredict.OreDictionary
import ooen.core.data.Condition
import ooen.core.data.ConditionEvaluator
import ooen.core.data.DataDirectory
import ooen.core.data.DataSource
import ooen.core.data.RefResolver
import ooen.core.data.StagedRegistry
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextIntExact
import ooen.core.data.StreamingJson.nextStringList
import ooen.materia.MateriaOreItems
import ooen.materia.MetalCatalog

internal object CrucibleInputs {
    private const val RESOURCE = "/ooen/transmutatio/crucible_inputs.json"
    private const val MILLIBUCKETS_PER_INGOT = 144
    val ORE_BLOCK_MELT_AMOUNT: Int
        get() = TransmutatioConfig.crucible.oreBlockMeltAmount

    private val metalAliasResources = mutableListOf<String>()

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

    private data class StagedInput(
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

    fun addMetalFluidAliases(path: String) {
        if (path !in metalAliasResources) metalAliasResources.add(path)
    }

    fun load() {
        val staged = StagedRegistry<StagedInput>()
        for (source in
            DataDirectory.directorySources("registries/crucible_melting", listOf(RESOURCE))) {
            readMeltSource(source, staged)
        }
        val aliases = readMetalFluidAliases()
        metalFluids =
            MetalCatalog.names()
                .mapNotNull { metal ->
                    val name = metal.lowercase()
                    val fluid =
                        (listOf("$name.molten", "molten.$name") + aliases[metal].orEmpty())
                            .firstNotNullOfOrNull(FluidRegistry::getFluid) ?: return@mapNotNull null
                    metal to fluid
                }
                .toMap()

        val itemMap = IdentityHashMap<Item, MutableList<ItemMelt>>()
        val oreList = mutableListOf<OreMelt>()
        val fluids = IdentityHashMap<Fluid, Boolean>()
        for (entry in staged.activeValues()) {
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
        RefResolver.logMemoryStats(
            "crucible_melting",
            mapOf("items" to byItem.size, "ores" to byOre.size),
        )
    }

    private fun readMeltSource(
        source: DataSource,
        staged: StagedRegistry<StagedInput>,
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
            var fluidName = "lava"
            var fallbackFluids: List<String> = emptyList()
            var amount: Int? = null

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
                    "fluid" -> fluidName = reader.nextString()
                    "fallbackFluids" -> fallbackFluids = reader.nextStringList()
                    "millibuckets" -> amount = reader.nextIntExact()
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
            val mb = requireNotNull(amount) { "Missing field: millibuckets" }
            require(mb in 1..PORCELAIN_CRUCIBLE_CAPACITY) { "Invalid millibuckets $mb" }
            if (metadata != null) {
                require(metadata in 0..<OreDictionary.WILDCARD_VALUE) {
                    "Invalid metadata $metadata"
                }
            }
            val resolvedItem = itemRef?.let { ref ->
                val combined = if (metadata != null && '@' !in ref) "$ref@$metadata" else ref
                RefResolver.resolveItem(combined).also {
                    if (it == null && !isOptional) {
                        throw IllegalArgumentException("Unknown item: $ref")
                    }
                }
            }
            require(resolvedItem != null || ore != null || isOptional) { "Missing item or ore" }
            if (resolvedItem == null && ore == null) return@forEachObjectInArray

            val fluidExpr =
                if (fallbackFluids.isEmpty()) {
                    fluidName
                } else {
                    (listOf(fluidName) + fallbackFluids).joinToString(" | ")
                }
            val fluid = RefResolver.resolveFluid(fluidExpr)
            if (fluid == null) {
                if (isOptional) return@forEachObjectInArray
                throw IllegalArgumentException("Unknown fluid: $fluidName")
            }
            staged.put(
                id,
                StagedInput(
                    item = resolvedItem?.item,
                    metadata = resolvedItem?.metadata ?: (metadata ?: 0),
                    ore = ore,
                    fluid = fluid,
                    amount = mb,
                ),
            )
        }
    }

    private fun readMetalFluidAliases(): Map<String, List<String>> {
        val result = hashMapOf<String, List<String>>()
        val sources =
            DataDirectory.directorySources("registries/molten_fluid_aliases", metalAliasResources)
        for (source in sources) {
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

    fun metalOutput(metal: String): FluidStack? =
        metalFluids[metal]?.let { FluidStack(it, MILLIBUCKETS_PER_INGOT) }

    fun produces(fluid: Fluid): Boolean =
        fluid === FluidRegistry.LAVA || producedFluids.containsKey(fluid)

    fun stacks(): Sequence<ItemStack> =
        (byItem.entries.asSequence().flatMap { (item, melts) ->
                melts.asSequence().map { ItemStack(item, 1, it.meta.toInt() and 0xFFFF) }
            } +
                byOre.asSequence().flatMap {
                    OreDictionary.getOres(it.oreName, false).asSequence()
                })
            .filterNot(ItemUtil::isStackInvalid)
            .distinctBy { ItemId.createNoCopy(it.item, it.itemDamage, it.tagCompound) }

    fun output(stack: ItemStack): FluidStack? {
        byItem[stack.item]?.let { melts ->
            for (melt in melts) {
                val meta = melt.meta.toInt() and 0xFFFF
                if (meta == OreDictionary.WILDCARD_VALUE || meta == stack.itemDamage) {
                    return FluidStack(melt.fluid, melt.amount)
                }
            }
        }
        if (byOre.isEmpty()) return null
        val ids = OreDictionary.getOreIDs(stack)
        if (ids.isEmpty()) return null
        for (melt in byOre) {
            for (id in ids) {
                if (id == melt.oreId) return FluidStack(melt.fluid, melt.amount)
            }
        }
        return null
    }
}
