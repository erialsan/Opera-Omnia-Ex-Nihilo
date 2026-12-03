package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.util.ResourceLocation
import thaumcraft.api.ThaumcraftApi
import thaumcraft.api.aspects.Aspect
import thaumcraft.api.aspects.AspectList
import thaumcraft.api.research.ResearchCategories
import thaumcraft.api.research.ResearchItem
import thaumcraft.api.research.ResearchPage

private const val CATEGORY = "OOEN_SKYBLOCK"
private const val START = "OOEN_THAUMIC_RESOURCES"
private const val FILTER = "OOEN_VIS_FILTER"
private const val MATRIX = "OOEN_RUNIC_MATRIX"
private const val PLANTS = "OOEN_THAUMIC_PLANTS"
private const val TOOLS = "OOEN_THAUMIUM_TOOLS"
private const val DOLLS = "OOEN_THAUMIC_DOLLS"
private const val HIVES = "OOEN_THAUMIC_HIVES"
private const val ADVANCED_HIVES = "OOEN_THAUMIC_INFUSION"
private const val TREES = "OOEN_THAUMIC_TREES"
private const val PORTAL = "OOEN_ELDRITCH_PORTAL"

internal fun registerThaumcraftResearch() {
    val shard = thaumcraftStack("ItemShard") ?: return
    ResearchCategories.registerCategory(
        CATEGORY,
        ResourceLocation("ooen_vita", "textures/items/porcelain_doll.png"),
        ResourceLocation("thaumcraft", "textures/gui/gui_researchback.png"),
    )
    ResearchItem(START, CATEGORY, AspectList(), 0, 0, 0, shard)
        .setPages(ResearchPage("ooen.research.$START"))
        .setStub()
        .setRound()
        .setAutoUnlock()
        .registerResearchItem()
    registerArcaneDevices()
    registerCruciblePlants()
    registerThaumiumResearch()
    registerDollResearch()
    registerHiveResearch()
    registerInfusionResearch()
}

private fun registerArcaneDevices() {
    val mesh = GameRegistry.findItem("ooen_cribrum", "string_mesh") ?: return
    val filter = thaumcraftStack("ItemResource", 8) ?: return
    val filterRecipe =
        ThaumcraftApi.addArcaneCraftingRecipe(
            FILTER,
            filter,
            aspects(5, Aspect.ORDER, Aspect.WATER),
            "MMM",
            "GMG",
            "MMM",
            'M',
            mesh,
            'G',
            Items.gold_ingot,
        )
    research(
        FILTER,
        filter,
        -2,
        0,
        aspects(10, Aspect.ORDER, Aspect.WATER),
        START,
        listOf(ResearchPage(filterRecipe)),
    )

    val matrix = thaumcraftStack("blockStoneDevice", 2) ?: return
    val stone = thaumcraftStack("blockCosmeticSolid", 6) ?: return
    val crystal = thaumcraftStack("blockCrystal", 6) ?: return
    val matrixRecipe =
        ThaumcraftApi.addArcaneCraftingRecipe(
            MATRIX,
            matrix,
            primalAspects(1),
            "SCS",
            "CEC",
            "SCS",
            'S',
            stone,
            'C',
            crystal,
            'E',
            Items.ender_pearl,
        )
    research(MATRIX, matrix, -4, 0, primalAspects(8), FILTER, listOf(ResearchPage(matrixRecipe)))
}

private fun registerCruciblePlants() {
    val shimmerleaf = thaumcraftStack("blockCustomPlant", 2) ?: return
    val recipes =
        listOf(
                Triple(2, ItemStack(Blocks.red_flower), Aspect.EXCHANGE),
                Triple(3, ItemStack(Blocks.yellow_flower), Aspect.FIRE),
                Triple(5, ItemStack(Blocks.brown_mushroom), Aspect.POISON),
            )
            .mapNotNull { (metadata, catalyst, aspect) ->
                val plant = thaumcraftStack("blockCustomPlant", metadata) ?: return@mapNotNull null
                ResearchPage(
                    ThaumcraftApi.addCrucibleRecipe(
                        PLANTS,
                        plant,
                        catalyst,
                        aspects(4, Aspect.MAGIC, Aspect.PLANT, aspect),
                    )
                )
            }
    research(PLANTS, shimmerleaf, 2, 0, aspects(10, Aspect.MAGIC, Aspect.PLANT), START, recipes)
}

private fun registerThaumiumResearch() {
    val barrel = nexusStack("barrel_thaumium") ?: return
    val hammer = nexusStack("thaumium_hammer") ?: return
    val thaumium = thaumcraftStack("ItemResource", 2) ?: return
    val nugget = thaumcraftStack("ItemNugget", 6) ?: return
    val barrelRecipe =
        ThaumcraftApi.addArcaneCraftingRecipe(
            TOOLS,
            barrel,
            aspects(5, Aspect.FIRE, Aspect.WATER),
            "T T",
            "T T",
            "TNT",
            'T',
            thaumium,
            'N',
            nugget,
        )
    val hammerRecipe =
        ThaumcraftApi.addArcaneCraftingRecipe(
            TOOLS,
            hammer,
            primalAspects(2),
            " T ",
            " ST",
            "S  ",
            'T',
            thaumium,
            'S',
            Items.stick,
        )
    research(
        TOOLS,
        barrel,
        0,
        -2,
        aspects(10, Aspect.TOOL, Aspect.MAGIC),
        START,
        listOf(ResearchPage(barrelRecipe), ResearchPage(hammerRecipe)),
    )
}

private fun registerDollResearch() {
    if (ResearchCategories.getResearch(TOOLS) == null) return
    val porcelain = GameRegistry.findItem("ooen_vita", "porcelain_doll") ?: return
    val pech = nexusStack("pech_doll") ?: return
    val pages = buildList {
        for ((key, aspect) in
            listOf("pech_doll" to Aspect.GREED, "crimson_doll" to Aspect.ELDRITCH)) {
            val doll = nexusStack(key) ?: continue
            add(
                ResearchPage(
                    ThaumcraftApi.addCrucibleRecipe(
                        DOLLS,
                        doll,
                        ItemStack(porcelain),
                        aspects(8, Aspect.MAGIC, Aspect.SOUL, aspect),
                    )
                )
            )
        }
    }
    research(DOLLS, pech, -2, -2, aspects(10, Aspect.MAGIC, Aspect.SOUL), TOOLS, pages)
}

private fun registerHiveResearch() {
    if (ResearchCategories.getResearch(TOOLS) == null) return
    val trap = nexusStack("infused_bee_trap") ?: return
    val hive = GameRegistry.findItem("MagicBees", "hive") ?: return
    val minorAspects = aspects(4, Aspect.AIR, Aspect.EARTH, Aspect.FIRE, Aspect.WATER)
    val basic =
        listOf(4, 3, 6).mapIndexedNotNull { variant, metadata ->
            val material =
                thaumcraftStack("ItemResource", metadata) ?: return@mapIndexedNotNull null
            ResearchPage(
                ThaumcraftApi.addArcaneCraftingRecipe(
                    HIVES,
                    ItemStack(hive, 1, variant),
                    minorAspects.copy(),
                    " M ",
                    "MTM",
                    " M ",
                    'M',
                    material,
                    'T',
                    trap,
                )
            )
        }
    research(HIVES, ItemStack(hive), 2, -2, aspects(10, Aspect.MAGIC, Aspect.BEAST), TOOLS, basic)

    val advanced =
        listOf(
                Blocks.stone to Aspect.EARTH,
                Blocks.nether_brick to Aspect.FIRE,
                Blocks.end_stone to Aspect.ELDRITCH,
            )
            .mapIndexed { variant, (block, aspect) ->
                ResearchPage(
                    ThaumcraftApi.addInfusionCraftingRecipe(
                        ADVANCED_HIVES,
                        ItemStack(hive, 1, variant + 3),
                        8 + variant * 2,
                        AspectList().add(Aspect.MAGIC, 64).add(Aspect.BEAST, 64).add(aspect, 32),
                        trap,
                        Array(8) { ItemStack(block) },
                    )
                )
            }
    research(
        ADVANCED_HIVES,
        ItemStack(hive, 1, 5),
        4,
        -2,
        aspects(16, Aspect.MAGIC, Aspect.BEAST),
        HIVES,
        advanced,
    )
}

private fun registerInfusionResearch() {
    if (ResearchCategories.getResearch(MATRIX) == null) return
    val greatwood = thaumcraftStack("blockCustomPlant", 0) ?: return
    val silverwood = thaumcraftStack("blockCustomPlant", 1) ?: return
    val witchWater = GameRegistry.findItem("ooen_transmutatio", "witch_water_bucket") ?: return
    val salisMundus = thaumcraftStack("ItemResource", SALIS_MUNDUS_META) ?: return
    val greatwoodRecipe =
        ThaumcraftApi.addInfusionCraftingRecipe(
            TREES,
            greatwood,
            10,
            primalAspects(64).add(Aspect.TREE, 128),
            ItemStack(Blocks.sapling, 1, 3),
            Array(6) { ItemStack(witchWater) } +
                arrayOf(
                    ItemStack(Blocks.red_flower),
                    ItemStack(Blocks.yellow_flower),
                ),
        )
    val silverwoodRecipe =
        ThaumcraftApi.addInfusionCraftingRecipe(
            TREES,
            silverwood,
            10,
            aspects(48, Aspect.MAGIC, Aspect.CRYSTAL, Aspect.ORDER).add(Aspect.TREE, 96),
            greatwood,
            arrayOf(
                salisMundus,
                ItemStack(Blocks.diamond_block),
                salisMundus.copy(),
                ItemStack(Blocks.diamond_block),
            ),
        )
    research(
        TREES,
        greatwood,
        -4,
        2,
        aspects(12, Aspect.TREE, Aspect.MAGIC),
        MATRIX,
        listOf(ResearchPage(greatwoodRecipe), ResearchPage(silverwoodRecipe)),
    )

    val kit = nexusStack("eldritch_altar_kit") ?: return
    val charm = thaumcraftStack("ItemResource", 10) ?: return
    val voidMetal = thaumcraftStack("ItemResource", 16) ?: return
    val eye = thaumcraftStack("ItemEldritchObject") ?: return
    val recipe =
        ThaumcraftApi.addInfusionCraftingRecipe(
            PORTAL,
            kit,
            25,
            aspects(64, Aspect.MAGIC, Aspect.VOID, Aspect.TRAVEL).add(Aspect.ELDRITCH, 32),
            charm,
            arrayOf(voidMetal, eye, eye.copy(), voidMetal.copy(), eye.copy(), eye.copy()),
        )
    research(
        PORTAL,
        kit,
        -2,
        2,
        aspects(16, Aspect.MAGIC, Aspect.VOID),
        TREES,
        listOf(ResearchPage(recipe)),
        hiddenParent = "VOIDMETAL",
    )
}

private fun research(
    key: String,
    icon: ItemStack,
    column: Int,
    row: Int,
    cost: AspectList,
    parent: String,
    recipes: List<ResearchPage>,
    hiddenParent: String? = null,
) {
    val pages = listOf(ResearchPage("ooen.research.$key")) + recipes
    val research =
        ResearchItem(key, CATEGORY, cost, column, row, 0, icon)
            .setPages(*pages.toTypedArray())
            .setParents(parent)
            .setSecondary()
    if (hiddenParent != null) research.setParentsHidden(hiddenParent)
    research.registerResearchItem()
}

private fun thaumcraftStack(id: String, metadata: Int = 0): ItemStack? =
    GameRegistry.findItem("Thaumcraft", id)?.let { ItemStack(it, 1, metadata) }

private fun nexusStack(id: String): ItemStack? =
    GameRegistry.findItem("ooen_nexus", id)?.let(::ItemStack)

private fun aspects(amount: Int, vararg types: Aspect): AspectList =
    AspectList().apply { for (type in types) add(type, amount) }

private fun primalAspects(amount: Int): AspectList =
    aspects(
        amount,
        Aspect.AIR,
        Aspect.EARTH,
        Aspect.FIRE,
        Aspect.WATER,
        Aspect.ORDER,
        Aspect.ENTROPY,
    )
