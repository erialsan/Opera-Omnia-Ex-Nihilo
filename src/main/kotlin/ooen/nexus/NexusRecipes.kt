package ooen.nexus

import com.gtnewhorizon.gtnhlib.util.data.BlockMeta
import cpw.mods.fml.common.Loader
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.entity.EntityList
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.core.data.DataDirectory
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextIntExact
import ooen.cribrum.TreeSeed
import ooen.fundamentum.BarrelMaterial
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.Fundamentum
import ooen.malleus.Hammer
import ooen.vessel.VesselItem
import ooen.vessel.WITCH_WATER_NAME
import ooen.vita.Dolls

internal const val SALIS_MUNDUS_META = 14
private const val THAUMIUM_BARREL_HARDNESS = 4f
private const val THAUMIUM_HAMMER_DURABILITY = 400

internal fun registerOtherWoodBarrels() {
    val planks = GameRegistry.findBlock("BiomesOPlenty", "planks") ?: return
    StreamingJson.forEachObjectInArray(
        DataDirectory.bundledResource("/ooen/nexus/bop_barrels.json"),
        strictOverride = true,
    ) { _, reader ->
        var wood: String? = null
        var plank = 0
        var slabId: String? = null
        var slabMetadata = 0
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "wood" -> wood = reader.nextString()
                "planks" -> plank = reader.nextIntExact()
                "slab" -> slabId = reader.nextString()
                "slabMetadata" -> slabMetadata = reader.nextIntExact()
                else -> reader.skipValue()
            }
        }
        val id = "barrel_${requireNotNull(wood)}"
        val resolvedSlabId = requireNotNull(slabId)
        val slab =
            if (resolvedSlabId == "minecraft:wooden_slab") {
                Blocks.wooden_slab
            } else {
                GameRegistry.findBlock("BiomesOPlenty", resolvedSlabId)
                    ?: return@forEachObjectInArray
            }
        val barrel =
            CompostBarrel(
                    null,
                    id,
                    BlockMeta(planks, plank),
                    kind = BarrelMaterial.WOOD,
                    hasJsonModel = false,
                )
                .setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerBlock(barrel, VesselItem::class.java, id)
        GameRegistry.addShapedRecipe(
            ItemStack(barrel),
            "P P",
            "P P",
            "PSP",
            'P',
            ItemStack(planks, 1, plank),
            'S',
            ItemStack(slab, 1, slabMetadata),
        )
    }
}

internal fun registerFoodPlusSeeds() {
    if (!Loader.isModLoaded("FoodPlus")) return
    val saplings =
        StreamingJson.readStringList(
                DataDirectory.bundledResource("/ooen/nexus/food_plus_saplings.json")
            )
            .mapNotNull { GameRegistry.findBlock("FoodPlus", it) }
    if (saplings.isEmpty()) return
    val id = "fruit_tree_seeds"
    GameRegistry.registerItem(TreeSeed(id, "ooen_nexus:rubber_seeds", saplings), id)
}

internal fun registerThaumcraftFeatures() {
    GameRegistry.findItem("Thaumcraft", "ItemResource") ?: return
    val barrel =
        CompostBarrel(null, "barrel_thaumium", BlockMeta(Blocks.iron_block, 0))
            .setHardness(THAUMIUM_BARREL_HARDNESS)
            .setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerBlock(barrel, VesselItem::class.java, "barrel_thaumium")
    val hammer =
        Hammer("thaumium_hammer", durability = THAUMIUM_HAMMER_DURABILITY)
            .setTextureName("ooen_malleus:iron_hammer")
            .setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerItem(hammer, "thaumium_hammer")
    registerResearchDoll("pech_doll", "thaumcraft.common.entities.monster.EntityPech")
    GameRegistry.findItem("Thaumcraft", "ItemEldritchObject") ?: return
    registerEldritchAltar()
    registerResearchDoll("crimson_doll", "thaumcraft.common.entities.monster.EntityCultistCleric")
}

internal fun registerWitcherySummoning() {
    val hand = GameRegistry.findItem("witchery", "witchhand") ?: return
    registerMagicalDoll("coven_doll", "com.emoniph.witchery.entity.EntityCovenWitch", hand)
}

internal fun registerMagicBeeRecipes() {
    GameRegistry.findItem("MagicBees", "hive") ?: return
    GameRegistry.findItem("Thaumcraft", "ItemResource") ?: return
    val trap =
        Item()
            .setUnlocalizedName("ooen.bee_trap")
            .setTextureName("wheat")
            .setCreativeTab(Fundamentum.creativeTab)
    val infused =
        Item()
            .setUnlocalizedName("ooen.infused_bee_trap")
            .setTextureName("ooen_cribrum:grass_seeds")
            .setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerItem(trap, "bee_trap")
    GameRegistry.registerItem(infused, "infused_bee_trap")
    GameRegistry.addRecipe(
        ShapedOreRecipe(
            ItemStack(trap),
            "SPS",
            "PHP",
            "SPS",
            'S',
            "stickWood",
            'P',
            "plankWood",
            'H',
            Blocks.hay_block,
        )
    )
}

private fun registerResearchDoll(
    id: String,
    entityClass: String,
) {
    val entity =
        EntityList.classToStringMapping.entries.firstOrNull { it.key.name == entityClass }?.value
            ?: return
    Dolls.registerSummoningItem(id, setOf(WITCH_WATER_NAME), entity, "ooen_vita:porcelain_doll")
}

private fun registerMagicalDoll(
    id: String,
    entityClass: String,
    corner: Any,
) {
    val entity =
        EntityList.classToStringMapping.entries.firstOrNull { it.key.name == entityClass }?.value
            ?: return
    Dolls.registerSummoning(
        id,
        setOf(WITCH_WATER_NAME),
        entity,
        corner,
        "ooen_vita:porcelain_doll",
    )
}
