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

private val filterResearch = ThaumcraftResearchNode(FILTER, column = -2, row = 0, parent = START)
private val matrixResearch = ThaumcraftResearchNode(MATRIX, column = -4, row = 0, parent = FILTER)
private val plantResearch = ThaumcraftResearchNode(PLANTS, column = 2, row = 0, parent = START)
private val toolResearch = ThaumcraftResearchNode(TOOLS, column = 0, row = -2, parent = START)
private val dollResearch = ThaumcraftResearchNode(DOLLS, column = -2, row = -2, parent = TOOLS)

private data class CruciblePlant(val metadata: Int, val catalyst: ItemStack, val aspect: Aspect)

internal data class ThaumcraftResearchNode(
    val key: String,
    val column: Int,
    val row: Int,
    val parent: String,
    val hiddenParent: String? = null,
)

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
    registerThaumcraftHiveResearch(TOOLS)
    registerThaumcraftInfusionResearch(MATRIX)
}

private fun registerArcaneDevices() {
    val mesh = GameRegistry.findItem("ooen_cribrum", "string_mesh") ?: return
    val filter = thaumcraftStack("ItemResource", metadata = 8) ?: return
    val filterRecipe =
        ThaumcraftApi.addArcaneCraftingRecipe(
            FILTER,
            filter,
            aspects(amount = 5, Aspect.ORDER, Aspect.WATER),
            "MMM",
            "GMG",
            "MMM",
            'M',
            mesh,
            'G',
            Items.gold_ingot,
        )
    registerThaumcraftNode(
        filterResearch,
        filter,
        aspects(amount = 10, Aspect.ORDER, Aspect.WATER),
        listOf(ResearchPage(filterRecipe)),
    )
    registerRunicMatrix()
}

private fun registerRunicMatrix() {
    val matrix = thaumcraftStack("blockStoneDevice", 2) ?: return
    val stone = thaumcraftStack("blockCosmeticSolid", metadata = 6) ?: return
    val crystal = thaumcraftStack("blockCrystal", metadata = 6) ?: return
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
    registerThaumcraftNode(
        matrixResearch,
        matrix,
        primalAspects(8),
        listOf(ResearchPage(matrixRecipe)),
    )
}

private fun registerCruciblePlants() {
    val shimmerleaf = thaumcraftStack("blockCustomPlant", 2) ?: return
    val recipes =
        listOf(
                CruciblePlant(metadata = 2, ItemStack(Blocks.red_flower), Aspect.EXCHANGE),
                CruciblePlant(metadata = 3, ItemStack(Blocks.yellow_flower), Aspect.FIRE),
                CruciblePlant(metadata = 5, ItemStack(Blocks.brown_mushroom), Aspect.POISON),
            )
            .mapNotNull { (metadata, catalyst, aspect) ->
                val plant = thaumcraftStack("blockCustomPlant", metadata) ?: return@mapNotNull null
                ResearchPage(
                    ThaumcraftApi.addCrucibleRecipe(
                        PLANTS,
                        plant,
                        catalyst,
                        aspects(amount = 4, Aspect.MAGIC, Aspect.PLANT, aspect),
                    )
                )
            }
    registerThaumcraftNode(
        plantResearch,
        shimmerleaf,
        aspects(amount = 10, Aspect.MAGIC, Aspect.PLANT),
        recipes,
    )
}

private fun registerThaumiumResearch() {
    val barrel = nexusStack("barrel_thaumium") ?: return
    val hammer = nexusStack("thaumium_hammer") ?: return
    val thaumium = thaumcraftStack("ItemResource", 2) ?: return
    val nugget = thaumcraftStack("ItemNugget", metadata = 6) ?: return
    val barrelRecipe =
        ThaumcraftApi.addArcaneCraftingRecipe(
            TOOLS,
            barrel,
            aspects(amount = 5, Aspect.FIRE, Aspect.WATER),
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
    registerThaumcraftNode(
        toolResearch,
        barrel,
        aspects(amount = 10, Aspect.TOOL, Aspect.MAGIC),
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
    registerThaumcraftNode(
        dollResearch,
        pech,
        aspects(amount = 10, Aspect.MAGIC, Aspect.SOUL),
        pages,
    )
}

// Kotlin 2.4 emits a single array for the Array initializer passed to this Java vararg.
@Suppress("SpreadOperator")
internal fun registerThaumcraftNode(
    node: ThaumcraftResearchNode,
    icon: ItemStack,
    cost: AspectList,
    recipes: List<ResearchPage>,
) {
    val research =
        ResearchItem(node.key, CATEGORY, cost, node.column, node.row, 0, icon)
            .setPages(
                *Array(recipes.size + 1) { index ->
                    if (index == 0) ResearchPage("ooen.research.${node.key}")
                    else recipes[index - 1]
                }
            )
            .setParents(node.parent)
            .setSecondary()
    if (node.hiddenParent != null) research.setParentsHidden(node.hiddenParent)
    research.registerResearchItem()
}

internal fun thaumcraftStack(id: String, metadata: Int = 0): ItemStack? =
    GameRegistry.findItem("Thaumcraft", id)?.let { ItemStack(it, 1, metadata) }

internal fun nexusStack(id: String): ItemStack? =
    GameRegistry.findItem("ooen_nexus", id)?.let(::ItemStack)

internal fun aspects(amount: Int, vararg types: Aspect): AspectList =
    AspectList().apply { for (type in types) add(type, amount) }

internal fun primalAspects(amount: Int): AspectList =
    aspects(
        amount,
        Aspect.AIR,
        Aspect.EARTH,
        Aspect.FIRE,
        Aspect.WATER,
        Aspect.ORDER,
        Aspect.ENTROPY,
    )
