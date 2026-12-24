package ooen.vita

import com.google.gson.stream.JsonReader
import net.minecraft.entity.EntityList
import net.minecraft.entity.EntityLiving
import net.minecraft.entity.passive.EntityChicken
import net.minecraft.entity.passive.EntityCow
import net.minecraft.entity.passive.EntityHorse
import net.minecraft.entity.passive.EntityMooshroom
import net.minecraft.entity.passive.EntityOcelot
import net.minecraft.entity.passive.EntityPig
import net.minecraft.entity.passive.EntitySheep
import net.minecraft.entity.passive.EntitySquid
import net.minecraft.entity.passive.EntityWolf
import net.minecraft.world.World
import ooen.core.data.Condition
import ooen.core.data.ConditionEvaluator
import ooen.core.data.DataDirectory
import ooen.core.data.StreamingJson
import ooen.vita.BaitType.Habitat.COLD
import ooen.vita.BaitType.Habitat.GRASS
import ooen.vita.BaitType.Habitat.JUNGLE
import ooen.vita.BaitType.Habitat.MYCELIUM
import ooen.vita.BaitType.Habitat.WATER

internal enum class BaitType(
    val id: String,
    defaultHabitat: Habitat = GRASS,
    private val factory: ((World) -> EntityLiving)? = null,
    val texture: String = id,
) {
    WOLF("wolf_bait", factory = ::EntityWolf),
    OCELOT("ocelot_bait", JUNGLE, ::EntityOcelot),
    COW("cow_bait", factory = ::EntityCow),
    PIG("pig_bait", factory = ::EntityPig),
    CHICKEN("chicken_bait", factory = ::EntityChicken),
    SHEEP("sheep_bait", factory = ::EntitySheep),
    SQUID("squid_bait", WATER, ::EntitySquid),
    HORSE("horse_bait", factory = ::EntityHorse),
    DONKEY(
        "donkey_bait",
        factory = { world -> EntityHorse(world).apply { setHorseType(1) } },
    ),
    MOOSHROOM("mooshroom_bait", MYCELIUM, ::EntityMooshroom, "cow_bait"),
    RABBIT("rabbit_bait", texture = "pig_bait"),
    POLAR_BEAR("polar_bear_bait", COLD, texture = "sheep_bait"),
    LLAMA("llama_bait", texture = "horse_bait"),
    PARROT("parrot_bait", JUNGLE, texture = "chicken_bait"),
    CAT("cat_bait", texture = "ocelot_bait"),
    FOX("fox_bait", texture = "wolf_bait"),
    TURTLE("turtle_bait", texture = "squid_bait");

    var habitat: Habitat = defaultHabitat
        private set

    private var customEntityId: String? = null
    private var disabledByData = false

    enum class Habitat {
        GRASS,
        JUNGLE,
        WATER,
        COLD,
        MYCELIUM,
    }

    private val entityId: String? by lazy {
        val kind = name.replace("_", "").lowercase()
        EntityList.stringToClassMapping.entries
            .asSequence()
            .filter { EntityLiving::class.java.isAssignableFrom(it.value) }
            .map { it.key }
            .filter {
                it.substringAfterLast(':').substringAfterLast('.').replace("_", "").lowercase() ==
                    kind
            }
            .sorted()
            .firstOrNull()
    }

    fun isAvailable(): Boolean =
        !disabledByData && (customEntityId != null || factory != null || entityId != null)

    fun createAnimal(world: World): EntityLiving? {
        if (disabledByData) return null
        customEntityId?.let {
            return EntityList.createEntityByName(it, world) as? EntityLiving
        }
        return factory?.invoke(world)
            ?: entityId?.let { EntityList.createEntityByName(it, world) as? EntityLiving }
    }

    companion object {
        fun loadCustomizations() {
            val byId = entries.associateBy { it.id }
            for (source in
                DataDirectory.directorySources(
                    "registries/baits",
                    listOf("/ooen/defaults/registries/baits.json"),
                )) {
                StreamingJson.forEachObjectInArray(source) { _, reader ->
                    applyCustomizationRow(reader, byId)
                }
            }
        }

        private fun applyCustomizationRow(
            reader: JsonReader,
            byId: Map<String, BaitType>,
        ) {
            var id: String? = null
            var disabled: Boolean? = null
            var conditions: List<Condition> = emptyList()
            var habitat: Habitat? = null
            var entity: String? = null
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "id" -> id = reader.nextString()
                    "disabled" -> disabled = reader.nextBoolean()
                    "conditions" -> conditions = ConditionEvaluator.readConditionList(reader)
                    "habitat" -> habitat = Habitat.valueOf(reader.nextString())
                    "entity" -> entity = reader.nextString()
                    else -> reader.skipValue()
                }
            }
            if (conditions.isNotEmpty() && !ConditionEvaluator.evaluateAll(conditions)) return
            val target = id?.let(byId::get) ?: return
            disabled?.let { target.disabledByData = it }
            habitat?.let { target.habitat = it }
            if (entity != null) target.customEntityId = entity
        }
    }
}
