package ooen.nexus

import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.item.ItemStack
import ooen.concreteOreStacks
import ooen.materia.FRAGMENTS_PER_ORE_BLOCK
import ooen.materia.MateriaOreItems
import ooen.materia.MetalCatalog
import ooen.transmutatio.CrucibleInputs
import tconstruct.library.crafting.Smeltery

private const val FALLBACK_METAL_MELT_TEMPERATURE = 650

internal fun registerSmelteryRecipes() {
    for (metal in MetalCatalog.names()) {
        val liquid = CrucibleInputs.metalOutput(metal) ?: continue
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
            val surfaceBlock = Block.getBlockFromItem(surface.item)
            for (stack in ores) {
                if (Smeltery.getSmelteryResult(stack) == null) {
                    Smeltery.addMelting(
                        stack,
                        surfaceBlock,
                        surface.itemDamage,
                        temperature,
                        liquid.copy(),
                    )
                }
            }
            val portion = liquid.copy().apply { amount /= FRAGMENTS_PER_ORE_BLOCK }
            for (stack in concreteOreStacks(fragment.oreKey(metal))) {
                if (Smeltery.getSmelteryResult(stack) == null) {
                    Smeltery.addMelting(
                        stack,
                        surfaceBlock,
                        surface.itemDamage,
                        temperature,
                        portion.copy(),
                    )
                }
            }
        }
    }
}
