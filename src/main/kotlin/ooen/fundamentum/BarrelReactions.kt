package ooen.fundamentum

import com.gtnewhorizon.gtnhlib.util.data.ItemId
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.oredict.OreDictionary
import ooen.BundledJson

internal object BarrelReactions {
    private const val RESOURCE = "/ooen/transmutatio/barrel_reactions.json"
    private val recipeResources = mutableListOf(RESOURCE)

    class Reaction(
        val fluid: Fluid,
        val ingredient: ItemStack,
        private val ore: String?,
        val product: ItemStack?,
        val liquid: Fluid?,
        val spawn: String?,
        val copyMetadata: Boolean,
    ) {
        fun matches(stack: ItemStack): Boolean =
            OreDictionary.itemMatches(ingredient, stack, false) ||
                (ore != null &&
                    OreDictionary.getOreIDs(stack).any { OreDictionary.getOreName(it) == ore })

        fun output(metadata: Int): ItemStack? =
            product?.copy()?.apply { if (copyMetadata) itemDamage = metadata }

        fun ingredientOptions(metadata: Int): List<ItemStack> {
            val primary = ingredient.copy().apply { if (copyMetadata) itemDamage = metadata }
            val alternatives = ore?.let { OreDictionary.getOres(it, false) }.orEmpty()
            return (listOf(primary) + alternatives)
                .mapNotNull { stack ->
                    val damage = stack.itemDamage
                    if (
                        copyMetadata && damage != metadata && damage != OreDictionary.WILDCARD_VALUE
                    ) {
                        return@mapNotNull null
                    }
                    stack.copy().apply {
                        stackSize = 1
                        if (copyMetadata) itemDamage = metadata
                    }
                }
                .distinctBy { ItemId.createNoCopy(it.item, it.itemDamage, it.tagCompound) }
        }
    }

    var entries: List<Reaction> = emptyList()
        private set

    fun addRecipeResource(path: String) {
        recipeResources.add(path)
    }

    fun load() {
        entries = recipeResources.flatMap(::readRecipes)
    }

    private fun readRecipes(path: String) =
        BundledJson.readArray(path).mapNotNull { element ->
            val row = element.asJsonObject
            val fluidName = row.get("fluid").asString
            val fluid =
                FluidRegistry.getFluid(fluidName)
                    ?: row.get("fallbackFluid")?.asString?.let(FluidRegistry::getFluid)
            val inputId = row.get("ingredient").asString
            val input = Item.itemRegistry.getObject(inputId) as? Item
            val outputId = row.get("output")?.asString
            val outputFluidName = row.get("outputFluid")?.asString
            require((outputId == null) != (outputFluidName == null)) {
                "$path: specify one item or fluid output for $inputId"
            }
            val output = outputId?.let { Item.itemRegistry.getObject(it) as? Item }
            val liquid = outputFluidName?.let(FluidRegistry::getFluid)
            if (fluid == null || input == null || (output == null && liquid == null)) {
                require(row.get("optional")?.asBoolean == true) {
                    "$path: unavailable ingredient or result for $fluidName + $inputId"
                }
                return@mapNotNull null
            }
            val copyMetadata = row.get("copyMetadata")?.asBoolean == true
            val anyMetadata = row.get("anyMetadata")?.asBoolean == true
            val inputMetadata = row.get("inputMetadata")?.asBigDecimal?.intValueExact()
            require(
                inputMetadata == null ||
                    (inputMetadata in 0..<OreDictionary.WILDCARD_VALUE &&
                        !copyMetadata &&
                        !anyMetadata)
            ) {
                "$path: invalid or conflicting inputMetadata for $inputId"
            }
            val metadata =
                if (copyMetadata || anyMetadata) {
                    OreDictionary.WILDCARD_VALUE
                } else {
                    inputMetadata ?: 0
                }
            Reaction(
                fluid,
                ItemStack(input, 1, metadata),
                row.get("ore")?.asString,
                output?.let(::ItemStack),
                liquid,
                row.get("spawn")?.asString,
                copyMetadata,
            )
        }
}
