package ooen.nexus

import ooen.core.concreteOreStacks
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm
import ooen.transmutatio.CrucibleInputs
import toops.tsteelworks.api.PluginFactory
import toops.tsteelworks.api.highoven.ISmeltingRegistry

private const val POWDER_MELT_TEMPERATURE = 650

internal fun registerHighOvenRecipes() {
    val registry =
        PluginFactory.getInstance(ISmeltingRegistry::class.java) as? ISmeltingRegistry ?: return
    for (metal in MetalCatalog.names()) {
        val output = CrucibleInputs.metalOutput(metal) ?: continue
        for (stack in concreteOreStacks(MetalForm.POWDER.oreKey(metal))) {
            if (registry.getMeltable(stack) == null) {
                registry.addMeltable(stack, true, output.copy(), POWDER_MELT_TEMPERATURE)
            }
        }
    }
}
