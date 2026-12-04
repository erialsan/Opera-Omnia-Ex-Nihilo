package ooen.nexus

import cpw.mods.fml.common.event.FMLInterModComms
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.VanillaWood

internal fun registerChiselVariations() {
    for (wood in VanillaWood.entries) {
        addVariation("ooenBarrels", "ooen_fundamentum", "barrel${wood.suffix}")
        addVariation("ooenSieves", "ooen_cribrum", "sieve${wood.suffix}")
    }
    for (material in listOf("marble", "limestone")) {
        val block = GameRegistry.findBlock("chisel", material) ?: continue
        val id = "${material}_chip"
        val chip =
            Item()
                .setUnlocalizedName("ooen.$id")
                .setTextureName("ooen_materia:small_ore_gravel_template")
                .setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerItem(chip, id)
        GameRegistry.addShapedRecipe(ItemStack(block), "CC", "CC", 'C', chip)
    }
}

private fun addVariation(
    group: String,
    module: String,
    block: String,
) {
    if (GameRegistry.findBlock(module, block) != null) {
        FMLInterModComms.sendMessage("chisel", "variation:add", "$group|$module:$block|0")
    }
}
