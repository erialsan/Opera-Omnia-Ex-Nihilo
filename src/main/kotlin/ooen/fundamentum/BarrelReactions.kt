package ooen.fundamentum

import com.google.gson.JsonObject
import com.gtnewhorizon.gtnhlib.util.data.ItemId
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.oredict.OreDictionary
import ooen.BundledJson

internal object BarrelReactions {
    private const val RESOURCE = "/ooen/transmutatio/barrel_reactions.json"
    private val recipeResources = mutableListOf(RESOURCE)

    sealed interface Result {
        data class Solid(val stack: ItemStack, val copyMetadata: Boolean) : Result

        data class Liquid(val fluid: Fluid) : Result
    }

    data class Mob(val name: String, val singleSpawn: Boolean)

    class Reaction(
        val fluid: Fluid,
        val ingredient: ItemStack,
        private val ore: String?,
        private val result: Result,
        val mob: Mob?,
        val barrelOnly: Boolean,
    ) {
        val copyMetadata: Boolean
            get() = (result as? Result.Solid)?.copyMetadata == true

        val product: ItemStack?
            get() = (result as? Result.Solid)?.stack

        val liquid: Fluid?
            get() = (result as? Result.Liquid)?.fluid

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

    fun find(
        fluid: FluidStack,
        ingredient: ItemStack,
        inCrucible: Boolean = false,
    ): Reaction? = entries.firstOrNull {
        (!inCrucible || !it.barrelOnly) && it.fluid == fluid.getFluid() && it.matches(ingredient)
    }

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
            val result = readResult(row, path, inputId)
            if (fluid == null || input == null || result == null) {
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
                result,
                row.get("spawn")?.asString?.let {
                    Mob(it, row.get("singleSpawn")?.asBoolean == true)
                },
                row.get("barrelOnly")?.asBoolean == true,
            )
        }

    private fun readResult(row: JsonObject, path: String, inputId: String): Result? {
        val outputId = row.get("output")?.asString
        val outputFluidName = row.get("outputFluid")?.asString
        require((outputId == null) != (outputFluidName == null)) {
            "$path: specify one item or fluid output for $inputId"
        }
        val outputMetadata = row.get("outputMetadata")?.asBigDecimal?.intValueExact() ?: 0
        require(outputMetadata in 0..<OreDictionary.WILDCARD_VALUE) {
            "$path: invalid outputMetadata for $inputId"
        }
        val copyMetadata = row.get("copyMetadata")?.asBoolean == true
        return resolveResult(outputId, outputFluidName, outputMetadata, copyMetadata)
            ?: row.get("fallbackOutput")?.asString?.let { fallback ->
                val count = row.get("fallbackOutputCount")?.asInt ?: 1
                require(count in 1..64) {
                    "$path: invalid fallback output count for $inputId"
                }
                (Item.itemRegistry.getObject(fallback) as? Item)?.let {
                    Result.Solid(ItemStack(it, count), copyMetadata)
                }
            }
    }

    private fun resolveResult(
        item: String?,
        fluid: String?,
        metadata: Int,
        copyMetadata: Boolean,
    ): Result? =
        if (item != null) {
            (Item.itemRegistry.getObject(item) as? Item)?.let {
                Result.Solid(ItemStack(it, 1, metadata), copyMetadata)
            }
        } else {
            fluid?.let(FluidRegistry::getFluid)?.let { Result.Liquid(it) }
        }
}
