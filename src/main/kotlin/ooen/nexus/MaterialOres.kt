package ooen.nexus

import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.core.BundledJson

internal fun registerMaterialOres() {
    for (element in BundledJson.readArray("/ooen/nexus/material_ores.json")) {
        val row = element.asJsonObject
        val id = row.get("item").asString
        val item = Item.itemRegistry.getObject(id) as? Item ?: continue
        val ore = row.get("ore").asString
        val metadata = row.get("metadata")?.asInt ?: 0
        val stack = ItemStack(item, 1, metadata)
        if (
            OreDictionary.getOres(ore, false).none { OreDictionary.itemMatches(it, stack, false) }
        ) {
            OreDictionary.registerOre(ore, stack)
        }
    }
}
