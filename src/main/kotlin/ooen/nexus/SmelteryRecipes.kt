package ooen.nexus

import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.FluidStack
import ooen.core.concreteOreStacks
import ooen.materia.FRAGMENTS_PER_ORE_BLOCK
import ooen.materia.MateriaOreItems
import ooen.materia.MetalCatalog
import ooen.transmutatio.CrucibleInputs
import tconstruct.library.crafting.Smeltery

private const val FALLBACK_METAL_MELT_TEMPERATURE = 650

internal fun registerSmelteryRecipes() {
    for (metal in MetalCatalog.names()) {
        val liquid = CrucibleInputs.metalOutput(metal) ?: continue
        val oreLiquid = FluidStack(liquid.getFluid(), CrucibleInputs.ORE_BLOCK_MELT_AMOUNT)
        val portion = liquid.copy().apply { amount /= FRAGMENTS_PER_ORE_BLOCK }
        val storage = concreteOreStacks("block$metal").firstOrNull()
        val temperature =
            storage?.let(Smeltery::getLiquifyTemperature)?.takeIf { it > 0 }
                ?: FALLBACK_METAL_MELT_TEMPERATURE
        for ((fragment, ore) in MateriaOreItems.forms) {
            val ores = concreteOreStacks(ore.oreKey(metal)).toList()
            val surface =
                ores.firstOrNull { Block.getBlockFromItem(it.item) != Blocks.air }
                    ?: storage
                    ?: ItemStack(Blocks.stone)
            for (stack in ores) registerMelting(stack, surface, temperature, oreLiquid)
            for (stack in concreteOreStacks(fragment.oreKey(metal))) {
                registerMelting(stack, surface, temperature, portion)
            }
        }
    }
}

private fun registerMelting(
    stack: ItemStack,
    surface: ItemStack,
    temperature: Int,
    output: FluidStack,
) {
    if (Smeltery.getSmelteryResult(stack) == null) {
        Smeltery.addMelting(
            stack,
            Block.getBlockFromItem(surface.item),
            surface.itemDamage,
            temperature,
            output.copy(),
        )
    }
}
