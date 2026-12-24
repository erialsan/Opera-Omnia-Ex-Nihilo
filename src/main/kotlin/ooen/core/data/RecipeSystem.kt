package ooen.core.data

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.item.ItemStack
import net.minecraft.item.crafting.CraftingManager
import net.minecraft.item.crafting.FurnaceRecipes
import net.minecraft.item.crafting.IRecipe
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapedOreRecipe
import net.minecraftforge.oredict.ShapelessOreRecipe
import ooen.core.VanillaWood
import ooen.core.data.StreamingJson.nextFloatFinite
import ooen.core.data.StreamingJson.nextStringList

private const val LOG2_WOOD_META_START = 4

internal data class RawRecipeEntry(
    val id: String?,
    val type: String,
    val disabled: Boolean,
    val required: Boolean,
    val conditions: List<Condition>,
    val output: String?,
    val nbt: String?,
    val input: String?,
    val pattern: List<String>,
    val keys: Map<String, String>,
    val ingredients: List<String>,
    val mirrored: Boolean,
    val xp: Float,
    val extra: Map<String, String>,
)

internal object RecipeSystem {
    private val defaultRecipeFiles =
        listOf(
            "recipes/fundamentum.json",
            "recipes/cribrum.json",
            "recipes/malleus.json",
            "recipes/transmutatio.json",
            "recipes/industria.json",
            "recipes/compressio.json",
            "recipes/vita.json",
        )

    private val customHandlers = hashMapOf<String, (RawRecipeEntry, String) -> Boolean>()

    init {
        for (path in defaultRecipeFiles) DataDirectory.registerDefault(path)
    }

    fun registerCustomType(
        type: String,
        handler: (RawRecipeEntry, String) -> Boolean,
    ) {
        customHandlers[type.lowercase()] = handler
    }

    fun loadAll(clearAfter: Boolean = true) {
        val sources =
            DataDirectory.directorySources(
                "recipes",
                defaultRecipeFiles.map { "/ooen/defaults/$it" },
            )
        loadSources(sources, clearAfter)
    }

    fun loadFile(relativePath: String) {
        val source = DataDirectory.singleSource(relativePath) ?: return
        loadSources(listOf(source), clearAfter = false)
    }

    private fun loadSources(
        sources: List<DataSource>,
        clearAfter: Boolean,
    ) {
        val staged = StagedRegistry<Pair<String, RawRecipeEntry>>()
        for (source in sources) readRecipeSource(source, staged)
        var registered = 0
        var removed = 0
        for ((_, pair) in staged.activeEntries()) {
            val (location, entry) = pair
            if (
                entry.conditions.isNotEmpty() && !ConditionEvaluator.evaluateAll(entry.conditions)
            ) {
                continue
            }
            when (RecipeApplier.dispatch(entry, location, customHandlers)) {
                DispatchResult.REGISTERED -> registered++
                DispatchResult.REMOVED -> removed++
                DispatchResult.SKIPPED -> Unit
            }
        }
        RefResolver.logMemoryStats(
            "recipes",
            mapOf("registered" to registered, "removed" to removed),
        )
        if (clearAfter) RefResolver.clearTransientState()
    }
}

private enum class DispatchResult {
    REGISTERED,
    REMOVED,
    SKIPPED,
}

private class RecipeDraft {
    val header = EntryHeader()
    var type: String? = null
    var output: String? = null
    var nbt: String? = null
    var input: String? = null
    var pattern: List<String> = emptyList()
    var keys: Map<String, String> = emptyMap()
    var ingredients: List<String> = emptyList()
    var mirrored = true
    var xp = 0f
    var variants: List<Map<String, String>>? = null
    val extra = linkedMapOf<String, String>()

    fun readField(
        field: String,
        reader: JsonReader,
    ) {
        if (header.tryReadField(field, reader)) return
        when (field) {
            "type" -> type = reader.nextString()
            "output" -> output = reader.nextString()
            "nbt" -> nbt = reader.nextString()
            "input" -> input = reader.nextString()
            "pattern" -> pattern = reader.nextStringList()
            "keys" -> keys = readStringMap(reader)
            "ingredients" -> ingredients = reader.nextStringList()
            "mirrored" -> mirrored = reader.nextBoolean()
            "xp" -> xp = reader.nextFloatFinite()
            "variants" -> variants = readVariants(reader)
            else -> readExtraScalar(field, reader)
        }
    }

    private fun readExtraScalar(
        field: String,
        reader: JsonReader,
    ) {
        when (reader.peek()) {
            JsonToken.BOOLEAN -> extra[field] = reader.nextBoolean().toString()
            JsonToken.STRING,
            JsonToken.NUMBER -> extra[field] = reader.nextString()
            else -> reader.skipValue()
        }
    }

    fun toEntry(): RawRecipeEntry =
        RawRecipeEntry(
            id = header.id,
            type = requireNotNull(type) { "Missing field: type" },
            disabled = header.disabled,
            required = header.required == true,
            conditions = header.conditions,
            output = output,
            nbt = nbt,
            input = input,
            pattern = pattern,
            keys = keys,
            ingredients = ingredients,
            mirrored = mirrored,
            xp = xp,
            extra = extra,
        )
}

private fun readRecipeSource(
    source: DataSource,
    staged: StagedRegistry<Pair<String, RawRecipeEntry>>,
) {
    StreamingJson.forEachObjectInArray(source) { location, reader ->
        val draft = RecipeDraft()
        while (reader.hasNext()) draft.readField(reader.nextName(), reader)
        val variants = draft.variants
        if (draft.header.disabled) {
            if (variants == null) {
                staged.disable(draft.header.id)
            } else {
                for (vars in variants) {
                    staged.disable(draft.header.id?.let { substituteVars(it, vars) })
                }
            }
            return@forEachObjectInArray
        }
        val base = draft.toEntry()
        if (variants == null) {
            staged.put(base.id, location to base)
        } else {
            for (vars in variants) {
                val expanded = expandVariant(base, vars)
                staged.put(expanded.id, location to expanded)
            }
        }
    }
}

private fun readStringMap(reader: JsonReader): Map<String, String> {
    val map = linkedMapOf<String, String>()
    reader.beginObject()
    while (reader.hasNext()) map[reader.nextName()] = reader.nextString()
    reader.endObject()
    return map
}

private fun readVariants(reader: JsonReader): List<Map<String, String>> =
    if (reader.peek() == JsonToken.STRING) {
        presetVariants(reader.nextString())
    } else {
        val list = mutableListOf<Map<String, String>>()
        reader.beginArray()
        while (reader.hasNext()) list.add(readStringMap(reader))
        reader.endArray()
        list
    }

private fun presetVariants(preset: String): List<Map<String, String>> =
    when (preset) {
        "vanilla_wood" -> {
            VanillaWood.entries.map { wood ->
                val logId =
                    if (wood.metadata >= LOG2_WOOD_META_START) "minecraft:log2" else "minecraft:log"
                mapOf(
                    "wood" to wood.name.lowercase(),
                    "suffix" to wood.suffix,
                    "meta" to wood.metadata.toString(),
                    "log" to logId,
                    "logMeta" to wood.logMetadata.toString(),
                )
            }
        }

        "stained_color" -> {
            (0..15).map { color -> mapOf("color" to color.toString()) }
        }

        "tool_tier" -> {
            listOf(
                mapOf("tier" to "wooden", "material" to "ore:plankWood"),
                mapOf("tier" to "stone", "material" to "ore:cobblestone"),
                mapOf("tier" to "iron", "material" to "ore:ingotIron"),
                mapOf("tier" to "golden", "material" to "ore:ingotGold"),
                mapOf("tier" to "diamond", "material" to "ore:gemDiamond"),
                mapOf("tier" to "emerald", "material" to "ore:gemEmerald"),
            )
        }

        else -> {
            throw IllegalArgumentException("Unknown variants preset: $preset")
        }
    }

private fun substituteVars(
    text: String,
    vars: Map<String, String>,
): String {
    var out = text
    for ((k, v) in vars) out = out.replace("{$k}", v)
    return out
}

private fun expandVariant(
    base: RawRecipeEntry,
    vars: Map<String, String>,
): RawRecipeEntry =
    base.copy(
        id = base.id?.let { substituteVars(it, vars) },
        output = base.output?.let { substituteVars(it, vars) },
        nbt = base.nbt?.let { substituteVars(it, vars) },
        input = base.input?.let { substituteVars(it, vars) },
        keys = base.keys.mapValues { (_, v) -> substituteVars(v, vars) },
        ingredients = base.ingredients.map { substituteVars(it, vars) },
        extra = base.extra.mapValues { (_, v) -> substituteVars(v, vars) },
    )

private object RecipeApplier {
    fun dispatch(
        entry: RawRecipeEntry,
        location: String,
        customHandlers: Map<String, (RawRecipeEntry, String) -> Boolean>,
    ): DispatchResult {
        val type = entry.type.lowercase()
        val custom = customHandlers[type]
        return when {
            type == "shaped" -> resultIf(applyShaped(entry, location), DispatchResult.REGISTERED)
            type == "shapeless" -> {
                resultIf(applyShapeless(entry, location), DispatchResult.REGISTERED)
            }
            type == "smelting" -> {
                resultIf(applySmelting(entry, location), DispatchResult.REGISTERED)
            }
            type == "remove_crafting" -> {
                resultIf(applyRemoveCrafting(entry, location), DispatchResult.REMOVED)
            }
            type == "remove_smelting" -> {
                resultIf(applyRemoveSmelting(entry, location), DispatchResult.REMOVED)
            }
            custom != null -> resultIf(custom(entry, location), DispatchResult.REGISTERED)
            else -> {
                StreamingJson.reportError(location, "Unknown recipe type: ${entry.type}")
                DispatchResult.SKIPPED
            }
        }
    }

    private fun resultIf(
        ok: Boolean,
        success: DispatchResult,
    ): DispatchResult = if (ok) success else DispatchResult.SKIPPED

    private fun applyShaped(
        entry: RawRecipeEntry,
        location: String,
    ): Boolean {
        val output = resolveOutputStack(entry, location) ?: return false
        val args = buildShapedArgs(entry, location) ?: return false
        @Suppress("SpreadOperator") // Forge 1.7.10 ShapedOreRecipe only accepts varargs Object...
        val recipe = ShapedOreRecipe(output, *args).setMirrored(entry.mirrored)
        GameRegistry.addRecipe(recipe)
        return true
    }

    private fun buildShapedArgs(
        entry: RawRecipeEntry,
        location: String,
    ): Array<Any>? {
        if (entry.pattern.isEmpty() || entry.keys.isEmpty()) {
            failOrSkip(entry, location, "Shaped recipe requires pattern and keys")
            return null
        }
        val args = ArrayList<Any>(entry.pattern.size + entry.keys.size * 2)
        args.addAll(entry.pattern)
        var error: String? = null
        for ((symbol, ref) in entry.keys) {
            val ingredient = if (symbol.length == 1) RefResolver.resolveIngredient(ref) else null
            error =
                when {
                    symbol.length != 1 -> "Pattern key must be 1 char: $symbol"
                    ingredient == null -> "Unresolved ingredient '$symbol': $ref"
                    else -> null
                }
            if (error != null || ingredient == null) break
            args.add(symbol[0])
            args.add(ingredient)
        }
        return if (error != null) {
            failOrSkip(entry, location, error)
            null
        } else {
            args.toTypedArray()
        }
    }

    private fun applyShapeless(
        entry: RawRecipeEntry,
        location: String,
    ): Boolean {
        val output = resolveOutputStack(entry, location) ?: return false
        val resolved = resolveIngredients(entry, location) ?: return false
        @Suppress(
            "SpreadOperator"
        ) // Forge 1.7.10 ShapelessOreRecipe only accepts varargs Object...
        GameRegistry.addRecipe(ShapelessOreRecipe(output, *resolved))
        return true
    }

    private fun resolveIngredients(
        entry: RawRecipeEntry,
        location: String,
    ): Array<Any>? {
        if (entry.ingredients.isEmpty()) {
            failOrSkip(entry, location, "Shapeless recipe requires ingredients")
            return null
        }
        val resolved = ArrayList<Any>(entry.ingredients.size)
        for (ref in entry.ingredients) {
            val ingredient = RefResolver.resolveIngredient(ref)
            if (ingredient == null) {
                failOrSkip(entry, location, "Unresolved ingredient: $ref")
                return null
            }
            resolved.add(ingredient)
        }
        return resolved.toTypedArray()
    }

    private fun resolveOutputStack(
        entry: RawRecipeEntry,
        location: String,
    ): ItemStack? {
        val outRef = entry.output
        if (outRef == null) {
            failOrSkip(entry, location, "Missing field: output")
            return null
        }
        val result = runCatching { RefResolver.resolveItem(outRef, entry.nbt)?.toItemStack() }
        val failure = result.exceptionOrNull()
        return if (failure != null) {
            if (failure !is IllegalArgumentException) throw failure
            StreamingJson.reportError(
                location,
                failure.message ?: "Invalid recipe output: $outRef",
                failure,
            )
            null
        } else {
            result.getOrNull().also {
                if (it == null) failOrSkip(entry, location, "Unresolved recipe output: $outRef")
            }
        }
    }

    private fun applySmelting(
        entry: RawRecipeEntry,
        location: String,
    ): Boolean {
        val inRef = entry.input ?: return failOrSkip(entry, location, "Missing field: input")
        val output = resolveOutputStack(entry, location) ?: return false
        val input =
            RefResolver.resolveItem(inRef)?.toItemStack()
                ?: return failOrSkip(entry, location, "Unresolved smelting input: $inRef")
        GameRegistry.addSmelting(input, output, entry.xp)
        return true
    }

    private fun applyRemoveCrafting(
        entry: RawRecipeEntry,
        location: String,
    ): Boolean {
        val outRef = entry.output ?: return failOrSkip(entry, location, "Missing field: output")
        val target =
            RefResolver.resolveItem(outRef)
                ?: return failOrSkip(entry, location, "Unresolved target output: $outRef")
        @Suppress("UNCHECKED_CAST") // Forge 1.7.10 exposes CraftingManager.recipeList as raw List.
        val list = CraftingManager.getInstance().recipeList as MutableList<IRecipe>
        val iterator = list.iterator()
        var removedAny = false
        while (iterator.hasNext()) {
            val out = iterator.next().recipeOutput ?: continue
            if (target.matches(out)) {
                iterator.remove()
                removedAny = true
            }
        }
        return removedAny
    }

    private fun applyRemoveSmelting(
        entry: RawRecipeEntry,
        location: String,
    ): Boolean {
        val inputTarget = entry.input?.let(RefResolver::resolveItem)
        val outputTarget = entry.output?.let(RefResolver::resolveItem)
        if (inputTarget == null && outputTarget == null) {
            return failOrSkip(entry, location, "remove_smelting needs resolvable input or output")
        }
        @Suppress("UNCHECKED_CAST") // Forge 1.7.10 exposes FurnaceRecipes.smeltingList as raw Map.
        val map = FurnaceRecipes.smelting().smeltingList as MutableMap<ItemStack, ItemStack>
        val iterator = map.entries.iterator()
        var removedAny = false
        while (iterator.hasNext()) {
            val (inStack, outStack) = iterator.next()
            val matchIn = inputTarget == null || inputTarget.matches(inStack)
            val matchOut =
                outputTarget == null ||
                    (outputTarget.item === outStack.item &&
                        (outputTarget.metadata == OreDictionary.WILDCARD_VALUE ||
                            outputTarget.metadata == outStack.itemDamage))
            if (matchIn && matchOut) {
                iterator.remove()
                removedAny = true
            }
        }
        return removedAny
    }
}

private fun failOrSkip(
    entry: RawRecipeEntry,
    location: String,
    message: String,
): Boolean {
    if (entry.required) StreamingJson.reportError(location, message)
    return false
}
