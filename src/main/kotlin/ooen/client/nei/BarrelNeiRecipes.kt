package ooen.client.nei

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.util.StatCollector
import net.minecraftforge.fluids.FluidRegistry
import ooen.fundamentum.COMPOST_CAPACITY
import ooen.fundamentum.COMPOST_TICKS
import ooen.fundamentum.HOT_FLUID_TEMPERATURE
import ooen.fundamentum.PlantInputs
import ooen.vessel.VesselAlchemy
import ooen.vessel.VesselKind
import ooen.vessel.WITCH_WATER_SECONDS

internal fun barrelRows(
    waterOnly: Boolean = false,
    hasHeatResistantBarrel: Boolean = false,
): List<Row> = buildList {
    val kind = if (waterOnly) VesselKind.WOODEN_CRUCIBLE else VesselKind.BARREL
    if (!waterOnly) addAll(compostRows())
    GameRegistry.findItem("ooen_transmutatio", "witch_water_bucket")?.let { bucket ->
        add(
            Row(
                listOf(listOf(ItemStack(Items.water_bucket)), listOf(ItemStack(Blocks.mycelium))),
                ItemStack(bucket),
                StatCollector.translateToLocalFormatted(
                    "ooen.nei.barrel.witch_water",
                    WITCH_WATER_SECONDS,
                ),
            )
        )
    }
    addAll(
        VesselAlchemy.entries
            .filter { !waterOnly || (!it.barrelOnly && it.fluid === FluidRegistry.WATER) }
            .flatMap { barrelReactionRows(it, hasHeatResistantBarrel) }
    )
    addAll(fluidAboveRows(kind, waterOnly, hasHeatResistantBarrel))
}

private fun compostRows(): List<Row> =
    PlantInputs.compostStacks()
        .groupBy { stackKey(PlantInputs.compostProduct(it)) }
        .values
        .map { group ->
            val product = PlantInputs.compostProduct(group.first())
            val compost = group.map { stack ->
                val units = PlantInputs.compostUnits(stack)
                stack.apply { stackSize = (COMPOST_CAPACITY + units - 1) / units }
            }
            Row(
                listOf(compost),
                product,
                StatCollector.translateToLocalFormatted(
                    "ooen.nei.barrel.compost",
                    COMPOST_TICKS / 20,
                ),
            )
        }

private fun fluidAboveRows(
    kind: VesselKind,
    waterOnly: Boolean,
    hasHeatResistantBarrel: Boolean,
): List<Row> {
    val detail =
        StatCollector.translateToLocal(
            if (waterOnly) "ooen.nei.crucible.fluid_above" else "ooen.nei.barrel.fluid_above"
        )
    return VesselAlchemy.fluidAboveRulesFor(kind).mapNotNull { rule ->
        val vesselFluid = FluidRegistry.getFluid(rule.vesselFluidName)
        val aboveFluid = FluidRegistry.getFluid(rule.aboveFluidName)
        val output = rule.resolveOutput()
        val heatResistantOnly = (vesselFluid?.temperature ?: 0) >= HOT_FLUID_TEMPERATURE
        val allowed = !heatResistantOnly || (!waterOnly && hasHeatResistantBarrel)
        val vesselBucket = vesselFluid?.takeIf { allowed }?.let(::bucket)
        val aboveBucket = aboveFluid?.let(::bucket)
        if (vesselBucket != null && aboveBucket != null && output != null) {
            Row(
                listOf(listOf(vesselBucket), listOf(aboveBucket)),
                ItemStack(output),
                detail,
                heatResistantOnly,
            )
        } else {
            null
        }
    }
}

private fun barrelReactionRows(
    reaction: VesselAlchemy.Reaction,
    hasHeatResistantBarrel: Boolean,
): List<Row> {
    val inputBucket = bucket(reaction.fluid) ?: return emptyList()
    val heatResistantOnly = reaction.fluid.temperature >= HOT_FLUID_TEMPERATURE
    if (heatResistantOnly && !hasHeatResistantBarrel) return emptyList()
    val details =
        if (heatResistantOnly) {
            StatCollector.translateToLocal("ooen.nei.barrel.heat_resistant")
        } else {
            ""
        }
    val variants = if (reaction.copyMetadata) 0..15 else 0..0
    return variants.mapNotNull { meta ->
        val output =
            reaction.output(meta) ?: reaction.liquid?.let(::bucket) ?: return@mapNotNull null
        Row(
            listOf(listOf(inputBucket), reaction.ingredientOptions(meta)),
            output,
            details,
            heatResistantOnly,
        )
    }
}
