package ooen.vita

import cpw.mods.fml.common.registry.GameRegistry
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
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapelessOreRecipe
import ooen.core.data.Condition
import ooen.core.data.ConditionEvaluator
import ooen.core.data.DataDirectory
import ooen.core.data.StreamingJson
import ooen.vita.BaitType.Habitat.COLD
import ooen.vita.BaitType.Habitat.GRASS
import ooen.vita.BaitType.Habitat.JUNGLE
import ooen.vita.BaitType.Habitat.MYCELIUM
import ooen.vita.BaitType.Habitat.WATER

private const val DYE_RED = 1
private const val DYE_GREEN = 2

internal enum class BaitType(
    val id: String,
    private val first: Item,
    private val second: Item,
    defaultHabitat: Habitat = GRASS,
    private val factory: ((World) -> EntityLiving)? = null,
    val texture: String = id,
) {
    WOLF("wolf_bait", Items.bone, Items.beef, factory = ::EntityWolf),
    OCELOT("ocelot_bait", Items.gunpowder, Items.fish, JUNGLE, ::EntityOcelot),
    COW("cow_bait", Items.wheat, Items.wheat, factory = ::EntityCow),
    PIG("pig_bait", Items.carrot, Items.carrot, factory = ::EntityPig),
    CHICKEN("chicken_bait", Items.wheat_seeds, Items.wheat_seeds, factory = ::EntityChicken),
    SHEEP("sheep_bait", Items.wheat, Items.wheat_seeds, factory = ::EntitySheep),
    SQUID("squid_bait", Items.fish, Items.fish, WATER, ::EntitySquid),
    HORSE("horse_bait", Items.golden_apple, Items.golden_apple, factory = ::EntityHorse),
    DONKEY(
        "donkey_bait",
        Items.golden_carrot,
        Items.golden_carrot,
        factory = { world ->
            EntityHorse(world).apply { setHorseType(1) }
        },
    ),
    MOOSHROOM(
        "mooshroom_bait",
        Item.getItemFromBlock(Blocks.red_mushroom),
        Items.wheat,
        MYCELIUM,
        ::EntityMooshroom,
        "cow_bait",
    ),
    RABBIT("rabbit_bait", Items.carrot, Items.melon_seeds, texture = "pig_bait"),
    POLAR_BEAR("polar_bear_bait", Items.snowball, Items.fish, COLD, texture = "sheep_bait"),
    LLAMA("llama_bait", Items.wheat, Items.sugar, texture = "horse_bait"),
    PARROT("parrot_bait", Items.dye, Items.dye, JUNGLE, texture = "chicken_bait"),
    CAT("cat_bait", Items.lead, Items.fish, texture = "ocelot_bait"),
    FOX("fox_bait", Items.chicken, Items.apple, texture = "wolf_bait"),
    TURTLE("turtle_bait", Items.wheat_seeds, Items.reeds, texture = "squid_bait");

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
                    var id: String? = null
                    var disabled = false
                    var conditions: List<Condition> = emptyList()
                    var habitat: Habitat? = null
                    var entity: String? = null
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "id" -> id = reader.nextString()
                            "disabled" -> disabled = reader.nextBoolean()
                            "conditions" ->
                                conditions = ConditionEvaluator.readConditionList(reader)
                            "habitat" -> habitat = Habitat.valueOf(reader.nextString())
                            "entity" -> entity = reader.nextString()
                            else -> reader.skipValue()
                        }
                    }
                    if (conditions.isNotEmpty() && !ConditionEvaluator.evaluateAll(conditions)) {
                        return@forEachObjectInArray
                    }
                    val target = id?.let(byId::get) ?: return@forEachObjectInArray
                    target.disabledByData = disabled
                    habitat?.let { target.habitat = it }
                    if (entity != null) target.customEntityId = entity
                }
            }
        }
    }

    fun registerRecipe(bait: AnimalBait) {
        val ingredients =
            when (this) {
                PARROT -> {
                    listOf(ItemStack(Items.dye, 1, DYE_RED), ItemStack(Items.dye, 1, DYE_GREEN))
                }

                FOX -> {
                    listOf(
                        ingredient(GameRegistry.findItem("etfuturum", "rabbit") ?: first),
                        ingredient(GameRegistry.findItem("etfuturum", "sweet_berries") ?: second),
                    )
                }

                else -> {
                    listOf(ingredient(first), ingredient(second))
                }
            }
        val (first, second) = ingredients
        GameRegistry.addRecipe(ShapelessOreRecipe(ItemStack(bait), first, second))
    }

    private fun ingredient(item: Item): ItemStack =
        ItemStack(item, 1, if (item == Items.fish) OreDictionary.WILDCARD_VALUE else 0)
}
