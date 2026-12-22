package ooen.core.data

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import cpw.mods.fml.common.Loader
import net.minecraft.block.Block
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
            is Condition.ModLoaded -> {
                isModLoaded(condition.modId)
            }

            is Condition.NotModLoaded -> {
                !isModLoaded(condition.modId)
            }

            is Condition.ItemExists -> {
                Item.itemRegistry.containsKey(condition.id)
            }

            is Condition.BlockExists -> {
                Block.blockRegistry.containsKey(condition.id)
            }

            is Condition.FluidExists -> {
                FluidRegistry.isFluidRegistered(condition.name)
            }

            is Condition.OreExists -> {
                concreteOreStacks(condition.ore).any()
            }

            is Condition.ConfigValue -> {
                evaluateConfig(condition)
            }

            is Condition.Preset -> {
                if (!visitingPresets.add(condition.name)) {
                    false
                } else {
                    val target = presets[condition.name]
                    val result = target != null && evaluate(target, visitingPresets)
                    visitingPresets.remove(condition.name)
                    result
                }
            }

            is Condition.AnyOf -> {
                condition.children.any { evaluate(it, visitingPresets) }
            }

            is Condition.Not -> {
                !evaluate(condition.child, visitingPresets)
            }
        }

    fun readConditionList(reader: JsonReader): List<Condition> {
        val list = mutableListOf<Condition>()
        reader.beginArray()
        while (reader.hasNext()) {
            list.add(readCondition(reader))
        }
        reader.endArray()
        return list
    }

    fun readCondition(reader: JsonReader): Condition {
        if (reader.peek() == JsonToken.STRING) return Condition.Preset(reader.nextString())
        reader.beginObject()
        var modLoaded: String? = null
        var notModLoaded: String? = null
        var itemExists: String? = null
        var blockExists: String? = null
        var fluidExists: String? = null
        var oreExists: String? = null
        var configKey: String? = null
        var configExpected: String? = null
        var configMin: Double? = null
        var configMax: Double? = null
        var preset: String? = null
        var anyOf: List<Condition>? = null
        var not: Condition? = null
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "modLoaded" -> modLoaded = reader.nextString()
                "notModLoaded" -> notModLoaded = reader.nextString()
                "itemExists" -> itemExists = reader.nextString()
                "blockExists" -> blockExists = reader.nextString()
                "fluidExists" -> fluidExists = reader.nextString()
                "oreExists" -> oreExists = reader.nextString()
                "config" -> configKey = reader.nextString()
                "value" -> configExpected = readScalarAsString(reader)
                "min" -> configMin = reader.nextDouble()
                "max" -> configMax = reader.nextDouble()
                "preset" -> preset = reader.nextString()
                "any" -> anyOf = readConditionList(reader)
                "not" -> not = readCondition(reader)
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return when {
            modLoaded != null -> Condition.ModLoaded(modLoaded)
            notModLoaded != null -> Condition.NotModLoaded(notModLoaded)
            itemExists != null -> Condition.ItemExists(itemExists)
            blockExists != null -> Condition.BlockExists(blockExists)
            fluidExists != null -> Condition.FluidExists(fluidExists)
            oreExists != null -> Condition.OreExists(oreExists)
            configKey != null ->
                Condition.ConfigValue(configKey, configExpected, configMin, configMax)
            preset != null -> Condition.Preset(preset)
            anyOf != null -> Condition.AnyOf(anyOf)
            not != null -> Condition.Not(not)
            else -> throw IllegalArgumentException("Empty or unknown condition object")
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

    private fun isModLoaded(modId: String): Boolean =
        modCache.getOrPut(modId) { Loader.isModLoaded(modId) }

    private fun evaluateConfig(check: Condition.ConfigValue): Boolean {
        val raw = OoenConfigRegistry.get(check.key) ?: return false
        if (check.min != null || check.max != null) {
            val number = (raw as? Number)?.toDouble() ?: return false
            if (check.min != null && number < check.min) return false
            if (check.max != null && number > check.max) return false
        }
        val expected = check.expected ?: return (raw as? Boolean) ?: true
        return when (raw) {
            is Boolean -> raw == expected.toBooleanStrictOrNull()
            is Number -> expected.toDoubleOrNull()?.let { raw.toDouble() == it } == true
            else -> raw.toString().equals(expected, ignoreCase = true)
        }
    }
}
