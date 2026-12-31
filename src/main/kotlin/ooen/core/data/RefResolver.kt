package ooen.core.data

import com.google.gson.stream.JsonReader
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.nbt.JsonToNBT
import net.minecraft.nbt.NBTException
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.oredict.OreDictionary
import ooen.core.concreteOreStacks
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm
import org.apache.logging.log4j.LogManager

private const val BYTES_PER_MIB = 1024L * 1024L

internal object RefResolver {
    private val logger = LogManager.getLogger("ooen_data")
    private val aliases = hashMapOf<String, String>()

    fun loadAliases(policy: DataPolicy = DataPolicy.fromConfig()) {
        aliases.clear()
        ConditionEvaluator.clearTransientState()
        val source = DataDirectory.singleSource("aliases.json", policy = policy) ?: return
        StreamingJson.read(source, policy) { reader ->
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "aliases" -> readAliasMap(reader, aliases)
                    "conditions" -> readConditionPresets(reader)
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
        }
    }

    fun clearTransientState() {
        aliases.clear()
        ConditionEvaluator.clearTransientState()
    }

    fun logMemoryStats(
        phase: String,
        counts: Map<String, Int>,
        policy: DataPolicy = DataPolicy.fromConfig(),
    ) {
        if (!policy.logMemoryStats) return
        val rt = Runtime.getRuntime()
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / BYTES_PER_MIB
        logger.info("OOEN data [{}]: counts={} usedHeap={}MiB", phase, counts, usedMb)
    }

    fun withMetadata(
        ref: String,
        metadata: Int?,
    ): String =
        if (metadata != null && '@' !in ref && !ref.startsWith("metal:")) "$ref@$metadata" else ref

    fun resolveItem(
        expression: String,
        nbtJson: String? = null,
    ): CompactStack? {
        val nbt = nbtJson?.let(RefLookup::parseNbt)
        return expandCandidates(expression, aliases).firstNotNullOfOrNull {
            RefLookup.resolveSingleItem(it, nbt)
        }
    }

    fun hasCountSuffix(ref: String): Boolean = RefLookup.splitCount(ref).second != null

    fun resolveItems(
        expression: String,
        tierMetals: List<String> = emptyList(),
        nbtJson: String? = null,
    ): List<CompactStack> {
        val nbt = nbtJson?.let(RefLookup::parseNbt)
        return expandCandidates(expression, aliases)
            .firstNotNullOfOrNull { candidate ->
                val resolved =
                    if (candidate.startsWith("metal:")) {
                        RefLookup.resolveMetalItems(candidate, tierMetals, nbt)
                    } else {
                        listOfNotNull(RefLookup.resolveSingleItem(candidate, nbt))
                    }
                resolved.takeIf(List<CompactStack>::isNotEmpty)
            }
            .orEmpty()
    }

    fun resolveBlock(
        expression: String,
        explicitMetadata: Int? = null,
        defaultMask: Short = metaMask(0),
    ): Pair<Block, Short>? {
        require(explicitMetadata == null || explicitMetadata in 0..15) {
            "Invalid block metadata: $explicitMetadata"
        }
        val resolved =
            expandCandidates(expression, aliases).firstNotNullOfOrNull {
                RefLookup.resolveSingleBlock(it, defaultMask)
            } ?: return null
        val mask = explicitMetadata?.let(::metaMask) ?: resolved.second
        return resolved.first to mask
    }

    fun resolveFluid(expression: String): Fluid? =
        expandCandidates(expression, aliases).firstNotNullOfOrNull { candidate ->
            FluidRegistry.getFluid(candidate.removePrefix("fluid:"))
        }

    // Returns either an OreDictionary key (String) or an ItemStack for
    // ShapedOreRecipe/ShapelessOreRecipe.
    fun resolveIngredient(expression: String): Any? =
        expandCandidates(expression, aliases)
            .firstNotNullOfOrNull(RefLookup::resolveSingleIngredient)
}

private fun readAliasMap(
    reader: JsonReader,
    aliases: MutableMap<String, String>,
) {
    reader.beginObject()
    while (reader.hasNext()) aliases[reader.nextName()] = reader.nextString()
    reader.endObject()
}

private fun readConditionPresets(reader: JsonReader) {
    reader.beginObject()
    while (reader.hasNext()) {
        val name = reader.nextName()
        ConditionEvaluator.registerPreset(name, ConditionEvaluator.readCondition(reader))
    }
    reader.endObject()
}

private fun expandCandidates(
    expression: String,
    aliases: Map<String, String>,
    visiting: MutableSet<String> = mutableSetOf(),
): List<String> = buildList {
    for (rawPart in expression.split('|')) {
        val part = rawPart.trim()
        if (part.isEmpty()) continue
        if (part.startsWith('$')) {
            val (aliasName, countOverride) = RefLookup.splitCount(part.substring(1))
            require(visiting.add(aliasName)) { "Circular alias reference: \$$aliasName" }
            aliases[aliasName]?.let { target ->
                for (expanded in expandCandidates(target, aliases, visiting)) {
                    add(
                        if (countOverride != null && !RefResolver.hasCountSuffix(expanded)) {
                            "$expanded*$countOverride"
                        } else {
                            expanded
                        }
                    )
                }
            }
            visiting.remove(aliasName)
        } else {
            add(part)
        }
    }
}

private object RefLookup {
    fun resolveSingleBlock(
        candidate: String,
        defaultMask: Short,
    ): Pair<Block, Short>? {
        val (noCount, _) = splitCount(candidate)
        val stripped = noCount.removePrefix("block:").removePrefix("item:")
        val (id, metaPart) = splitMeta(stripped)
        val block =
            if (Block.blockRegistry.containsKey(id)) {
                (Block.blockRegistry.getObject(id) as? Block)?.takeUnless { it === Blocks.air }
            } else {
                null
            } ?: return null
        val mask =
            when (metaPart) {
                null -> defaultMask
                "*" -> META_MASK_ALL
                else -> metaMask(metaPart.toInt())
            }
        return block to mask
    }

    fun resolveSingleIngredient(candidate: String): Any? {
        val (body, _) = splitCount(candidate)
        return if (body.startsWith("ore:")) {
            val oreName = body.removePrefix("ore:")
            oreName.takeIf { concreteOreStacks(it).any() }
        } else {
            resolveSingleItem(candidate, nbt = null)?.toItemStack()
        }
    }

    fun resolveSingleItem(
        candidate: String,
        nbt: NBTTagCompound?,
    ): CompactStack? {
        val (body, count) = splitCount(candidate)
        val amount = (count ?: 1).also { require(it in 1..64) { "Invalid stack count: $it" } }
        return when {
            body.startsWith("ore:") -> {
                concreteOreStacks(body.removePrefix("ore:")).firstOrNull()?.let { stack ->
                    CompactStack(
                        item = stack.item,
                        meta = stack.itemDamage.toShort(),
                        count = amount.toByte(),
                        nbt = nbt ?: (stack.tagCompound?.copy() as? NBTTagCompound),
                    )
                }
            }

            body.startsWith("metal:") -> {
                resolveMetalItems(candidate, emptyList(), nbt).firstOrNull()
            }

            else -> {
                resolveRegistryItem(body, amount, nbt)
            }
        }
    }

    private fun resolveRegistryItem(
        body: String,
        amount: Int,
        nbt: NBTTagCompound?,
    ): CompactStack? {
        val stripped = body.removePrefix("item:").removePrefix("block:")
        val (id, metaPart) = splitMeta(stripped)
        val item =
            (Item.itemRegistry.getObject(id) as? Item)
                ?: (Block.blockRegistry.getObject(id) as? Block)?.let(Item::getItemFromBlock)
                ?: return null
        val meta =
            when (metaPart) {
                null -> 0
                "*" -> OreDictionary.WILDCARD_VALUE
                else -> {
                    metaPart.toInt().also {
                        require(it in 0..<OreDictionary.WILDCARD_VALUE) {
                            "Invalid item metadata: $it"
                        }
                    }
                }
            }
        return CompactStack(item, meta.toShort(), amount.toByte(), nbt)
    }

    fun resolveMetalItems(
        candidate: String,
        tierMetals: List<String>,
        nbt: NBTTagCompound?,
    ): List<CompactStack> {
        val (body, count) = splitCount(candidate)
        val amount = (count ?: 1).also { require(it in 1..64) { "Invalid stack count: $it" } }
        val parts = body.removePrefix("metal:").split(':')
        require(parts.size == 2) { "Invalid metal ref (expected metal:<name|*>:FORM): $candidate" }
        val metalSpec = parts[0]
        val form = MetalForm.valueOf(parts[1])
        val metals = if (metalSpec == "*") tierMetals else listOf(metalSpec)
        return metals
            .mapNotNull { metal -> MetalCatalog.candidates(metal, form).firstOrNull() }
            .map { stack ->
                CompactStack(
                    item = stack.item,
                    meta = stack.itemDamage.toShort(),
                    count = amount.toByte(),
                    nbt = nbt ?: (stack.tagCompound?.copy() as? NBTTagCompound),
                )
            }
    }

    fun splitCount(ref: String): Pair<String, Int?> {
        val star = ref.lastIndexOf('*')
        val count =
            if (star > 0 && ref[star - 1] != '@') ref.substring(star + 1).toIntOrNull() else null
        return if (count == null) ref to null else ref.substring(0, star) to count
    }

    private fun splitMeta(ref: String): Pair<String, String?> {
        val at = ref.lastIndexOf('@')
        return if (at < 0) ref to null else ref.substring(0, at) to ref.substring(at + 1)
    }

    fun parseNbt(raw: String): NBTTagCompound {
        val parsed =
            try {
                JsonToNBT.func_150315_a(raw)
            } catch (exception: NBTException) {
                throw IllegalArgumentException("Invalid NBT: $raw", exception)
            }
        return requireNotNull(parsed as? NBTTagCompound) { "Expected compound NBT tag: $raw" }
    }
}
