package ooen.nexus

import ooen.concreteOreStacks
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm
import ooen.transmutatio.CrucibleInputs
import toops.tsteelworks.api.PluginFactory
import toops.tsteelworks.api.highoven.ISmeltingRegistry

internal fun registerHighOvenRecipes() {
    val registry =
        PluginFactory.getInstance(ISmeltingRegistry::class.java) as? ISmeltingRegistry ?: return
    for (metal in MetalCatalog.names()) {
        val output = CrucibleInputs.metalOutput(metal) ?: continue
        for (stack in concreteOreStacks(MetalForm.POWDER.oreKey(metal))) {
            if (registry.getMeltable(stack) == null) {
                registry.addMeltable(stack, true, output.copy(), 650)
            }
        }
    }
}
