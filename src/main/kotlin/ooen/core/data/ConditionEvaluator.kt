package ooen.core.data

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import cpw.mods.fml.common.Loader
import net.minecraft.block.Block
import net.minecraft.entity.EntityList
import net.minecraft.item.Item
import net.minecraftforge.fluids.FluidRegistry
import ooen.core.OoenConfigRegistry
import ooen.core.concreteOreStacks

internal sealed interface Condition {
    data class ModLoaded(val modId: String) : Condition

    data class NotModLoaded(val modId: String) : Condition

    data class ItemExists(val id: String) : Condition

    data class BlockExists(val id: String) : Condition

    data class FluidExists(val name: String) : Condition

    data class OreExists(val ore: String) : Condition

    data class EntityExists(val entity: String) : Condition

    data class ConfigValue(
        val key: String,
        val expected: String? = null,
        val min: Double? = null,
        val max: Double? = null,
    ) : Condition

    data class Preset(val name: String) : Condition

    data class AnyOf(val children: List<Condition>) : Condition

    data class Not(val child: Condition) : Condition
}

internal object ConditionEvaluator {
    private val presets = hashMapOf<String, Condition>()
    private val modCache = hashMapOf<String, Boolean>()

    fun registerPreset(
        name: String,
        condition: Condition,
    ) {
        presets[name] = condition
    }

    fun clearTransientState() {
        presets.clear()
        modCache.clear()
    }

    fun evaluateAll(conditions: List<Condition>): Boolean = conditions.all { evaluate(it) }

    fun evaluate(
        condition: Condition,
        visitingPresets: MutableSet<String> = mutableSetOf(),
    ): Boolean =
        when (condition) {
            is Condition.ModLoaded -> isModLoaded(condition.modId)
            is Condition.NotModLoaded -> !isModLoaded(condition.modId)
            is Condition.ItemExists -> Item.itemRegistry.containsKey(condition.id)
            is Condition.BlockExists -> Block.blockRegistry.containsKey(condition.id)
            is Condition.FluidExists -> FluidRegistry.isFluidRegistered(condition.name)
            is Condition.OreExists -> concreteOreStacks(condition.ore).any()
            is Condition.EntityExists -> entityExists(condition.entity)
            is Condition.ConfigValue -> evaluateConfig(condition)
            is Condition.Preset -> evaluatePreset(condition.name, visitingPresets)
            is Condition.AnyOf -> condition.children.any { evaluate(it, visitingPresets) }
            is Condition.Not -> !evaluate(condition.child, visitingPresets)
        }

    fun readConditionList(reader: JsonReader): List<Condition> {
        val list = mutableListOf<Condition>()
        reader.beginArray()
        while (reader.hasNext()) list.add(readCondition(reader))
        reader.endArray()
        return list
    }

    fun readCondition(reader: JsonReader): Condition {
        if (reader.peek() == JsonToken.STRING) return Condition.Preset(reader.nextString())
        val draft = ConditionDraft()
        reader.beginObject()
        while (reader.hasNext()) draft.readField(reader.nextName(), reader)
        reader.endObject()
        return draft.build()
    }

    private fun evaluatePreset(
        name: String,
        visiting: MutableSet<String>,
    ): Boolean {
        if (!visiting.add(name)) return false
        val target = presets[name]
        val result = target != null && evaluate(target, visiting)
        visiting.remove(name)
        return result
    }

    private fun isModLoaded(modId: String): Boolean =
        modCache.getOrPut(modId) { Loader.isModLoaded(modId) }
}

private class ConditionDraft {
    private var primary: Condition? = null
    private var configKey: String? = null
    private var configExpected: String? = null
    private var configMin: Double? = null
    private var configMax: Double? = null

    fun readField(
        name: String,
        reader: JsonReader,
    ) {
        when (name) {
            "config" -> {
                require(configKey == null) { "Duplicate 'config' key in condition object" }
                configKey = reader.nextString()
            }
            "value" -> configExpected = readScalarAsString(reader)
            "min" -> configMin = reader.nextDouble()
            "max" -> configMax = reader.nextDouble()
            else -> {
                val parsed = readPrimaryCondition(name, reader) ?: return
                require(primary == null) { "Multiple condition keys in one condition object" }
                primary = parsed
            }
        }
    }

    fun build(): Condition {
        val key = configKey
        require(key == null || primary == null) {
            "Cannot combine 'config' with another condition key"
        }
        return when {
            key != null -> Condition.ConfigValue(key, configExpected, configMin, configMax)
            primary != null -> requireNotNull(primary)
            else -> throw IllegalArgumentException("Empty or unknown condition object")
        }
    }
}

private fun readPrimaryCondition(
    name: String,
    reader: JsonReader,
): Condition? =
    when (name) {
        "modLoaded" -> Condition.ModLoaded(reader.nextString())
        "notModLoaded" -> Condition.NotModLoaded(reader.nextString())
        "itemExists" -> Condition.ItemExists(reader.nextString())
        "blockExists" -> Condition.BlockExists(reader.nextString())
        "fluidExists" -> Condition.FluidExists(reader.nextString())
        "oreExists" -> Condition.OreExists(reader.nextString())
        "entityExists" -> Condition.EntityExists(reader.nextString())
        "preset" -> Condition.Preset(reader.nextString())
        "any" -> Condition.AnyOf(ConditionEvaluator.readConditionList(reader))
        "not" -> Condition.Not(ConditionEvaluator.readCondition(reader))
        else -> {
            reader.skipValue()
            null
        }
    }

private fun readScalarAsString(reader: JsonReader): String =
    when (reader.peek()) {
        JsonToken.BOOLEAN -> reader.nextBoolean().toString()
        JsonToken.NUMBER,
        JsonToken.STRING -> reader.nextString()
        else -> {
            reader.skipValue()
            ""
        }
    }

private fun entityExists(target: String): Boolean {
    val entities = EntityList.stringToClassMapping
    if (entities.containsKey(target)) return true
    val normalized = target.replace("_", "").lowercase()
    return entities.keys.any { key ->
        key.substringAfterLast(':').substringAfterLast('.').replace("_", "").lowercase() ==
            normalized
    }
}

private fun evaluateConfig(check: Condition.ConfigValue): Boolean {
    val raw = OoenConfigRegistry.get(check.key) ?: return false
    if (!matchesRange(raw, check.min, check.max)) return false
    val expected = check.expected ?: return (raw as? Boolean) ?: true
    return matchesExpected(raw, expected)
}

private fun matchesRange(
    raw: Any,
    min: Double?,
    max: Double?,
): Boolean {
    if (min == null && max == null) return true
    val number = (raw as? Number)?.toDouble() ?: return false
    return (min == null || number >= min) && (max == null || number <= max)
}

private fun matchesExpected(
    raw: Any,
    expected: String,
): Boolean =
    when (raw) {
        is Boolean -> raw == expected.toBooleanStrictOrNull()
        is Number -> expected.toDoubleOrNull()?.let { raw.toDouble() == it } == true
        else -> raw.toString().equals(expected, ignoreCase = true)
    }
