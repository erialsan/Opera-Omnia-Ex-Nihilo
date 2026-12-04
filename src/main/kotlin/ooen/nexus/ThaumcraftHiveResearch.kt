package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import thaumcraft.api.ThaumcraftApi
import thaumcraft.api.aspects.Aspect
import thaumcraft.api.research.ResearchCategories
import thaumcraft.api.research.ResearchPage

private const val HIVES = "OOEN_THAUMIC_HIVES"
private const val ADVANCED_HIVES = "OOEN_THAUMIC_INFUSION"
private const val ADVANCED_HIVE_ICON_METADATA = 5
private const val ADVANCED_HIVE_SECONDARY_ASPECTS = 32
private val advancedHiveResearch =
    ThaumcraftResearchNode(ADVANCED_HIVES, column = 4, row = -2, parent = HIVES)

private data class HiveMaterials(
    val variant: Int,
    val thaumcraftMetadata: Int,
)

internal fun registerThaumcraftHiveResearch(toolsResearch: String) {
    if (ResearchCategories.getResearch(toolsResearch) == null) return
    val trap = nexusStack("infused_bee_trap") ?: return
    val hive = GameRegistry.findItem("MagicBees", "hive") ?: return
    val minorAspects = aspects(amount = 4, Aspect.AIR, Aspect.EARTH, Aspect.FIRE, Aspect.WATER)
    val basic =
        listOf(
                HiveMaterials(variant = 0, thaumcraftMetadata = 4),
                HiveMaterials(variant = 1, thaumcraftMetadata = 3),
                HiveMaterials(variant = 2, thaumcraftMetadata = 6),
            )
            .mapNotNull { (variant, metadata) ->
                val material = thaumcraftStack("ItemResource", metadata) ?: return@mapNotNull null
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
    registerThaumcraftNode(
        ThaumcraftResearchNode(HIVES, column = 2, row = -2, parent = toolsResearch),
        ItemStack(hive),
        aspects(amount = 10, Aspect.MAGIC, Aspect.BEAST),
        basic,
    )

    registerAdvancedHives(hive, trap)
}

private fun registerAdvancedHives(
    hive: Item,
    trap: ItemStack,
) {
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
                        aspects(amount = 64, Aspect.MAGIC, Aspect.BEAST)
                            .add(aspect, ADVANCED_HIVE_SECONDARY_ASPECTS),
                        trap,
                        Array(8) { ItemStack(block) },
                    )
                )
            }
    registerThaumcraftNode(
        advancedHiveResearch,
        ItemStack(hive, 1, ADVANCED_HIVE_ICON_METADATA),
        aspects(amount = 16, Aspect.MAGIC, Aspect.BEAST),
        advanced,
    )
}
