package ooen.transmutatio

import com.gtnewhorizon.gtnhlib.util.ItemUtil
import com.gtnewhorizon.gtnhlib.util.data.ItemId
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.oredict.OreDictionary
import ooen.core.BundledJson
import ooen.materia.MateriaOreItems
import ooen.materia.MetalCatalog

internal object CrucibleInputs {
    private const val RESOURCE = "/ooen/transmutatio/crucible_inputs.json"
    private const val MILLIBUCKETS_PER_INGOT = 144
    val ORE_BLOCK_MELT_AMOUNT: Int
        get() = TransmutatioConfig.crucible.oreBlockMeltAmount

    private val metalAliasResources = mutableListOf<String>()

    private data class Input(
        val item: Item?,
        val metadata: Int,
        val ore: String?,
        val fluid: Fluid,
        val amount: Int,
    )

    private lateinit var inputs: List<Input>
    private var metalFluids = emptyMap<String, Fluid>()

    fun addMetalFluidAliases(path: String) {
        metalAliasResources.add(path)
    }

    fun load() {
        val liquids =
            BundledJson.readArray(RESOURCE).mapNotNull { element ->
                val row = element.asJsonObject
                val amount = row.get("millibuckets").asBigDecimal.intValueExact()
                require(amount in 1..PORCELAIN_CRUCIBLE_CAPACITY) {
                    "$RESOURCE: invalid millibuckets $amount"
                }
                val id = row.get("item")?.asString
                val item = id?.let { Item.itemRegistry.getObject(it) as? Item }
                require(id == null || item != null) { "$RESOURCE: unknown item $id" }
                val ore = row.get("ore")?.asString
                require(item != null || ore != null) { "$RESOURCE: missing item or ore" }
                val metadata = row.get("metadata")?.asBigDecimal?.intValueExact() ?: 0
                require(metadata in 0..<OreDictionary.WILDCARD_VALUE) {
                    "$RESOURCE: invalid metadata $metadata"
                }
                val fluidName = row.get("fluid")?.asString ?: "lava"
                val fluid =
                    FluidRegistry.getFluid(fluidName)
                        ?: row.getAsJsonArray("fallbackFluids")?.firstNotNullOfOrNull {
                            FluidRegistry.getFluid(it.asString)
                        }
                if (fluid == null) {
                    require(row.get("optional")?.asBoolean == true) {
                        "$RESOURCE: unknown fluid $fluidName"
                    }
                    return@mapNotNull null
                }
                Input(item, metadata, ore, fluid, amount)
            }
        val aliases =
            metalAliasResources.flatMap(BundledJson::readArray).associate { element ->
                val row = element.asJsonObject
                row.get("metal").asString to row.getAsJsonArray("fluids").map { it.asString }
            }
        metalFluids =
            MetalCatalog.names()
                .mapNotNull { metal ->
                    val name = metal.lowercase()
                    val fluid =
                        (listOf("$name.molten", "molten.$name") + aliases[metal].orEmpty())
                            .firstNotNullOfOrNull(FluidRegistry::getFluid) ?: return@mapNotNull null
                    metal to fluid
                }
                .toMap()
        val metals = metalFluids.flatMap { (metal, fluid) ->
            MateriaOreItems.forms.map { (_, ore) ->
                Input(null, 0, ore.oreKey(metal), fluid, ORE_BLOCK_MELT_AMOUNT)
            }
        }
        inputs = liquids + metals
    }

    fun metalOutput(metal: String): FluidStack? =
        metalFluids[metal]?.let { FluidStack(it, MILLIBUCKETS_PER_INGOT) }

    fun produces(fluid: Fluid): Boolean =
        fluid === FluidRegistry.LAVA || inputs.any { it.fluid === fluid }

    fun stacks(): Sequence<ItemStack> =
        inputs
            .asSequence()
            .flatMap { input ->
                listOfNotNull(input.item?.let { ItemStack(it, 1, input.metadata) }).asSequence() +
                    input.ore?.let { OreDictionary.getOres(it, false).asSequence() }.orEmpty()
            }
            .filterNot(ItemUtil::isStackInvalid)
            .distinctBy { ItemId.createNoCopy(it.item, it.itemDamage, it.tagCompound) }

    fun output(stack: ItemStack): FluidStack? {
        inputs
            .firstOrNull { it.item === stack.item && it.metadata == stack.itemDamage }
            ?.let {
                return FluidStack(it.fluid, it.amount)
            }
        val ores = OreDictionary.getOreIDs(stack).map(OreDictionary::getOreName)
        return inputs.firstOrNull { it.ore in ores }?.let { FluidStack(it.fluid, it.amount) }
    }
}
