package ooen.vita

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.entity.EntityLiving
import net.minecraft.entity.passive.EntityChicken
import net.minecraft.entity.passive.EntityCow
import net.minecraft.entity.passive.EntityHorse
import net.minecraft.entity.passive.EntityOcelot
import net.minecraft.entity.passive.EntityPig
import net.minecraft.entity.passive.EntitySheep
import net.minecraft.entity.passive.EntitySquid
import net.minecraft.entity.passive.EntityWolf
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapelessOreRecipe
import ooen.vita.BaitType.Habitat.GRASS
import ooen.vita.BaitType.Habitat.JUNGLE
import ooen.vita.BaitType.Habitat.WATER

internal enum class BaitType(
    val id: String,
    private val first: Item,
    private val second: Item,
    val habitat: Habitat = GRASS,
    val createAnimal: (World) -> EntityLiving,
) {
    WOLF("wolf_bait", Items.bone, Items.beef, createAnimal = ::EntityWolf),
    OCELOT("ocelot_bait", Items.gunpowder, Items.fish, JUNGLE, ::EntityOcelot),
    COW("cow_bait", Items.wheat, Items.wheat, createAnimal = ::EntityCow),
    PIG("pig_bait", Items.carrot, Items.carrot, createAnimal = ::EntityPig),
    CHICKEN("chicken_bait", Items.wheat_seeds, Items.wheat_seeds, createAnimal = ::EntityChicken),
    SHEEP("sheep_bait", Items.wheat, Items.wheat_seeds, createAnimal = ::EntitySheep),
    SQUID("squid_bait", Items.fish, Items.fish, WATER, ::EntitySquid),
    HORSE("horse_bait", Items.golden_apple, Items.golden_apple, createAnimal = ::EntityHorse),
    DONKEY(
        "donkey_bait",
        Items.golden_carrot,
        Items.golden_carrot,
        createAnimal = { world ->
            EntityHorse(world).apply { setHorseType(1) }
        },
    );

    enum class Habitat {
        GRASS,
        JUNGLE,
        WATER,
    }

    fun registerRecipe(bait: AnimalBait) {
        GameRegistry.addRecipe(
            ShapelessOreRecipe(ItemStack(bait), ingredient(first), ingredient(second))
        )
    }

    private fun ingredient(item: Item): ItemStack =
        ItemStack(item, 1, if (item == Items.fish) OreDictionary.WILDCARD_VALUE else 0)
}
