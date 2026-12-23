package ooen.nexus

import com.gtnewhorizon.gtnhlib.api.thaumcraft.EnhancedInfusionRecipe
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import thaumcraft.api.ThaumcraftApi
import thaumcraft.api.aspects.Aspect
import thaumcraft.api.research.ResearchCategories
import thaumcraft.api.research.ResearchPage

private const val TREES = "OOEN_THAUMIC_TREES"
private const val PORTAL = "OOEN_ELDRITCH_PORTAL"
private const val GREATWOOD_WITCH_WATER_BUCKETS = 6
private const val TREE_INFUSION_INSTABILITY = 10
private const val SILVERWOOD_TREE_ASPECTS = 96
private const val PORTAL_INFUSION_INSTABILITY = 25
private const val PORTAL_ELDRITCH_ASPECTS = 32

internal fun registerThaumcraftInfusionResearch(matrix: String) {
    if (ResearchCategories.getResearch(matrix) == null) return
    val greatwood = thaumcraftStack("blockCustomPlant", 0) ?: return
    val silverwood = thaumcraftStack("blockCustomPlant", 1) ?: return
    val witchWater = GameRegistry.findItem("ooen_transmutatio", "witch_water_bucket") ?: return
    val salisMundus = thaumcraftStack("ItemResource", SALIS_MUNDUS_META) ?: return
    val greatwoodRecipe =
        EnhancedInfusionRecipe.addEnhancedInfusionCraftingRecipe(
            TREES,
            greatwood,
            TREE_INFUSION_INSTABILITY,
            primalAspects(64).add(Aspect.TREE, 128),
            ItemStack(Blocks.sapling, 1, 3),
            Array(GREATWOOD_WITCH_WATER_BUCKETS) { ItemStack(witchWater) } +
                arrayOf(
                    ItemStack(Blocks.red_flower),
                    ItemStack(Blocks.yellow_flower),
                ),
            listOf(
                EnhancedInfusionRecipe.Replacement(
                    ItemStack(witchWater),
                    ItemStack(Items.bucket),
                    false,
                )
            ),
        )
    val silverwoodRecipe =
        ThaumcraftApi.addInfusionCraftingRecipe(
            TREES,
            silverwood,
            TREE_INFUSION_INSTABILITY,
            aspects(amount = 48, Aspect.MAGIC, Aspect.CRYSTAL, Aspect.ORDER)
                .add(Aspect.TREE, SILVERWOOD_TREE_ASPECTS),
            greatwood,
            arrayOf(
                salisMundus,
                ItemStack(Blocks.diamond_block),
                salisMundus.copy(),
                ItemStack(Blocks.diamond_block),
            ),
        )
    registerThaumcraftNode(
        ThaumcraftResearchNode(TREES, column = -4, row = 2, parent = matrix),
        greatwood,
        aspects(amount = 12, Aspect.TREE, Aspect.MAGIC),
        listOf(ResearchPage(greatwoodRecipe), ResearchPage(silverwoodRecipe)),
    )
    registerEldritchPortal()
}

private fun registerEldritchPortal() {
    val kit = nexusStack("eldritch_altar_kit") ?: return
    val charm = thaumcraftStack("ItemResource", metadata = 10) ?: return
    val voidMetal = thaumcraftStack("ItemResource", metadata = 16) ?: return
    val eye = thaumcraftStack("ItemEldritchObject") ?: return
    val recipe =
        ThaumcraftApi.addInfusionCraftingRecipe(
            PORTAL,
            kit,
            PORTAL_INFUSION_INSTABILITY,
            aspects(64, Aspect.MAGIC, Aspect.VOID, Aspect.TRAVEL)
                .add(Aspect.ELDRITCH, PORTAL_ELDRITCH_ASPECTS),
            charm,
            arrayOf(voidMetal, eye, eye.copy(), voidMetal.copy(), eye.copy(), eye.copy()),
        )
    registerThaumcraftNode(
        ThaumcraftResearchNode(
            PORTAL,
            column = -2,
            row = 2,
            parent = TREES,
            hiddenParent = "VOIDMETAL",
        ),
        kit,
        aspects(amount = 16, Aspect.MAGIC, Aspect.VOID),
        listOf(ResearchPage(recipe)),
    )
}
