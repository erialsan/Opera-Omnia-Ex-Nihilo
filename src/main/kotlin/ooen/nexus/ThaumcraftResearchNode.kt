package ooen.nexus

import net.minecraft.item.ItemStack
import thaumcraft.api.aspects.AspectList
import thaumcraft.api.research.ResearchItem
import thaumcraft.api.research.ResearchPage

internal const val THAUMCRAFT_RESEARCH_CATEGORY = "OOEN_SKYBLOCK"

internal data class ThaumcraftResearchNode(
    val key: String,
    val column: Int,
    val row: Int,
    val parent: String,
    val hiddenParent: String? = null,
)

// Kotlin 2.4 emits a single array for the Array initializer passed to this Java vararg.
@Suppress("SpreadOperator")
internal fun registerThaumcraftNode(
    node: ThaumcraftResearchNode,
    icon: ItemStack,
    cost: AspectList,
    recipes: List<ResearchPage>,
) {
    val research =
        ResearchItem(node.key, THAUMCRAFT_RESEARCH_CATEGORY, cost, node.column, node.row, 0, icon)
            .setPages(
                *Array(recipes.size + 1) { index ->
                    if (index == 0) {
                        ResearchPage("ooen.research.${node.key}")
                    } else {
                        recipes[index - 1]
                    }
                }
            )
            .setParents(node.parent)
            .setSecondary()
    if (node.hiddenParent != null) research.setParentsHidden(node.hiddenParent)
    research.registerResearchItem()
}
