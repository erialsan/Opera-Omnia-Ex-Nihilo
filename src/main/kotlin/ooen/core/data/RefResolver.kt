package ooen.core.data

import com.google.gson.stream.JsonReader
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.nbt.JsonToNBT
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.oredict.OreDictionary
import ooen.core.concreteOreStacks
import ooen.fundamentum.FundamentumConfig
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm
import org.apache.logging.log4j.LogManager

internal object RefResolver {
    private val logger = LogManager.getLogger("ooen_data")
    private val aliases = hashMapOf<String, String>()

    fun registerAlias(
        name: String,
        target: String,
    ) {
        aliases[name] = target
    }

    fun loadAliases() {
        aliases.clear()
        ConditionEvaluator.clearTransientState()
        val source = DataDirectory.singleSource("aliases.json") ?: return
        StreamingJson.read(source) { reader ->
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "aliases" -> readAliasMap(reader)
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
    ) {
        if (!FundamentumConfig.data.logMemoryStats) return
        val rt = Runtime.getRuntime()
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
        logger.info("OOEN data [{}]: counts={} usedHeap={}MiB", phase, counts, usedMb)
    }

    private fun readAliasMap(reader: JsonReader) {
        reader.beginObject()
        while (reader.hasNext()) {
            aliases[reader.nextName()] = reader.nextString()
        }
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

    // Expands $alias references and splits pipe-delimited fallbacks left-to-right.
    fun expandCandidates(
        expression: String,
        visiting: MutableSet<String> = mutableSetOf(),
    ): List<String> = buildList {
        for (rawPart in expression.split('|')) {
            val part = rawPart.trim()
            if (part.isEmpty()) continue
            if (part.startsWith('$')) {
                val (aliasName, countOverride) = splitCount(part.substring(1))
                require(visiting.add(aliasName)) { "Circular alias reference: \$$aliasName" }
                val target = aliases[aliasName]
                if (target != null) {
                    for (expanded in expandCandidates(target, visiting)) {
                        add(
                            if (countOverride != null && '*' !in expanded) {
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

    fun resolveItem(
        expression: String,
        nbtJson: String? = null,
    ): CompactStack? {
        val nbt = nbtJson?.let(::parseNbt)
        for (candidate in expandCandidates(expression)) {
            val stack = resolveSingleItem(candidate, nbt)
            if (stack != null) return stack
        }
        return null
    }

    fun resolveItems(
        expression: String,
        tierMetals: List<String> = emptyList(),
        nbtJson: String? = null,
    ): List<CompactStack> {
        val nbt = nbtJson?.let(::parseNbt)
        for (candidate in expandCandidates(expression)) {
            if (candidate.startsWith("metal:")) {
                val resolved = resolveMetalItems(candidate, tierMetals)
                if (resolved.isNotEmpty()) return resolved
                continue
            }
            val single = resolveSingleItem(candidate, nbt)
            if (single != null) return listOf(single)
        }
        return emptyList()
    }

    fun resolveBlock(expression: String): Pair<Block, Short>? {
        for (candidate in expandCandidates(expression)) {
            val (noCount, _) = splitCount(candidate)
            val stripped = noCount.removePrefix("block:").removePrefix("item:")
            val (id, metaPart) = splitMeta(stripped)
            if (!Block.blockRegistry.containsKey(id)) continue
            val block = Block.blockRegistry.getObject(id) as? Block ?: continue
            if (block === Blocks.air) continue
            val mask =
                when (metaPart) {
                    null -> metaMask(0)
                    "*" -> META_MASK_ALL
                    else -> metaMask(metaPart.toInt())
                }
            return block to mask
        }
        return null
    }

    fun resolveFluid(expression: String): Fluid? {
        for (candidate in expandCandidates(expression)) {
            val name = candidate.removePrefix("fluid:")
            val fluid = FluidRegistry.getFluid(name)
            if (fluid != null) return fluid
        }
        return null
    }

    // Returns either an OreDictionary key (String) or an ItemStack for
    // ShapedOreRecipe/ShapelessOreRecipe.
    fun resolveIngredient(expression: String): Any? {
        for (candidate in expandCandidates(expression)) {
            val (body, _) = splitCount(candidate)
            if (body.startsWith("ore:")) {
                val oreName = body.removePrefix("ore:")
                if (concreteOreStacks(oreName).any()) return oreName
                continue
            }
            val stack = resolveSingleItem(candidate, nbt = null)
            if (stack != null) return stack.toItemStack()
        }
        return null
    }

    fun resolveOreName(expression: String): String? {
        for (candidate in expandCandidates(expression)) {
            if (candidate.startsWith("ore:")) return candidate.removePrefix("ore:")
        }
        return null
    }

    private fun resolveSingleItem(
        candidate: String,
        nbt: NBTTagCompound?,
    ): CompactStack? {
        val (body, count) = splitCount(candidate)
        val amount = (count ?: 1).also { require(it in 1..64) { "Invalid stack count: $it" } }
        return when {
            body.startsWith("ore:") -> {
                val ore = body.removePrefix("ore:")
                val stack = concreteOreStacks(ore).firstOrNull() ?: return null
                CompactStack(
                    item = stack.item,
                    meta = stack.itemDamage.toShort(),
                    count = amount.toByte(),
                    nbt = nbt ?: (stack.tagCompound?.copy() as? NBTTagCompound),
                )
            }

            body.startsWith("metal:") -> {
                resolveMetalItems(candidate, emptyList()).firstOrNull()
            }

            else -> {
                val stripped = body.removePrefix("item:").removePrefix("block:")
                val (id, metaPart) = splitMeta(stripped)
                val item =
                    (Item.itemRegistry.getObject(id) as? Item)
                        ?: (Block.blockRegistry.getObject(id) as? Block)?.let(
                            Item::getItemFromBlock
                        )
                        ?: return null
                val meta =
                    when (metaPart) {
                        null -> 0
                        "*" -> OreDictionary.WILDCARD_VALUE
                        else -> {
                            val parsed = metaPart.toInt()
                            require(parsed in 0..<OreDictionary.WILDCARD_VALUE) {
                                "Invalid item metadata: $parsed"
                            }
                            parsed
                        }
                    }
                CompactStack(item, meta.toShort(), amount.toByte(), nbt)
            }
        }
    }

    private fun resolveMetalItems(
        candidate: String,
        tierMetals: List<String>,
    ): List<CompactStack> {
        val (body, count) = splitCount(candidate)
        val amount = (count ?: 1).also { require(it in 1..64) { "Invalid stack count: $it" } }
        val parts = body.removePrefix("metal:").split(':')
        require(parts.size == 2) { "Invalid metal ref (expected metal:<name|*>:FORM): $candidate" }
        val metalSpec = parts[0]
        val form = MetalForm.valueOf(parts[1])
        val metals = if (metalSpec == "*") tierMetals else listOf(metalSpec)
        return metals.mapNotNull { metal ->
            MetalCatalog.candidates(metal, form).firstOrNull()?.let { stack ->
                CompactStack(stack.item, stack.itemDamage.toShort(), amount.toByte())
            }
        }
    }

    private fun splitCount(ref: String): Pair<String, Int?> {
        val star = ref.lastIndexOf('*')
        if (star <= 0) return ref to null
        // Distinguish "@*" wildcard metadata from "*count".
        if (ref[star - 1] == '@') return ref to null
        val count = ref.substring(star + 1).toIntOrNull() ?: return ref to null
        return ref.substring(0, star) to count
    }

    private fun splitMeta(ref: String): Pair<String, String?> {
        val at = ref.lastIndexOf('@')
        if (at < 0) return ref to null
        return ref.substring(0, at) to ref.substring(at + 1)
    }

    private fun parseNbt(raw: String): NBTTagCompound =
        requireNotNull(JsonToNBT.func_150315_a(raw) as? NBTTagCompound) {
            "Expected compound NBT tag: $raw"
        }
}
