package ooen.client.nei

import codechicken.nei.PositionedStack
import codechicken.nei.item.ItemFluidDisplay
import com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatUtil
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.StatCollector
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.IFluidBlock
import ooen.fundamentum.PlantInputs
import ooen.transmutatio.CrucibleHeat
import ooen.transmutatio.CrucibleInputs
import ooen.transmutatio.PLANT_WATER_YIELD

internal fun crucibleRows(wooden: Boolean): List<Row> {
    val inputs = if (wooden) PlantInputs.stacks().asSequence() else CrucibleInputs.stacks()
    return inputs
        .flatMap { stack ->
            PositionedStack(stack.copy(), 0, 0).apply { generatePermutations() }.items.asSequence()
        }
        .mapNotNull { stack ->
            val output =
                if (wooden) {
                    FluidStack(FluidRegistry.WATER, PLANT_WATER_YIELD).takeIf {
                        PlantInputs.accepts(stack)
                    }
                } else {
                    CrucibleInputs.output(stack)
                }
            output?.let { stack.apply { stackSize = 1 } to (it.getFluid() to it.amount) }
        }
        .distinctBy { stackKey(it.first) }
        .groupBy({ it.second }, { it.first })
        .flatMap { (liquid, stacks) ->
            val (fluid, amount) = liquid
            val output = ItemFluidDisplay.createStack(FluidStack(fluid, amount))
            val details =
                StatCollector.translateToLocalFormatted(
                    "ooen.nei.crucible.yield",
                    NumberFormatUtil.formatFluid(amount),
                )
            stacks.chunked(OUTPUTS_PER_PAGE).map { page ->
                Row(
                    page.map(::listOf),
                    listOf(Output(output)),
                    details,
                    layout = Layout.INPUT_GRID,
                )
            }
        }
}

internal fun crucibleHeatRows(crucible: Item?): List<Row> {
    if (crucible == null) return emptyList()
    return CrucibleHeat.sources()
        .mapNotNull { entry ->
            val block = entry.block
            val metadata = entry.blockMeta
            val rate = CrucibleHeat.rate(block, metadata)
            if (rate <= 0) return@mapNotNull null
            val fluid =
                when (block) {
                    Blocks.lava,
                    Blocks.flowing_lava -> {
                        FluidRegistry.LAVA
                    }

                    else -> {
                        (block as? IFluidBlock)?.fluid ?: FluidRegistry.lookupFluidForBlock(block)
                    }
                }
            val source = heatSourceStack(block, metadata, fluid)
            val name =
                when {
                    block === Blocks.fire || source == null -> {
                        block.localizedName
                    }

                    fluid != null && CrucibleHeat.rate(block, 0) != CrucibleHeat.rate(block, 1) -> {
                        StatCollector.translateToLocalFormatted(
                            if (metadata == 0) {
                                "ooen.nei.crucible.source_fluid"
                            } else {
                                "ooen.nei.crucible.flowing_fluid"
                            },
                            fluid.getLocalizedName(FluidStack(fluid, BUCKET_VOLUME)),
                        )
                    }

                    else -> {
                        source.displayName
                    }
                }
            Row(
                listOfNotNull(source?.let(::listOf)),
                ItemStack(crucible),
                StatCollector.translateToLocalFormatted(
                    "ooen.nei.crucible.heat_rate",
                    name,
                    NumberFormatUtil.formatFluid(rate),
                ),
            )
        }
        .distinctBy { it.inputs.flatten().map(::stackKey) to it.details }
        .toList()
}

private fun heatSourceStack(
    block: Block,
    metadata: Int,
    fluid: Fluid?,
): ItemStack? =
    when {
        block === Blocks.fire -> {
            ItemStack(Items.flint_and_steel)
        }

        fluid != null -> {
            bucket(fluid) ?: ItemFluidDisplay.createStack(FluidStack(fluid, BUCKET_VOLUME))
        }

        else -> {
            Item.getItemFromBlock(block)?.let { ItemStack(it, 1, metadata) }
        }
    }
