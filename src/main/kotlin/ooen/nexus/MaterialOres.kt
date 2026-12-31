package ooen.nexus

import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import ooen.core.data.DataDirectory
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextIntExact

internal fun registerMaterialOres() {
    StreamingJson.forEachObjectInArray(
        DataDirectory.bundledResource("/ooen/nexus/material_ores.json"),
        strictOverride = true,
    ) { _, reader ->
        var id: String? = null
        var ore: String? = null
        var metadata = 0
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "item" -> id = reader.nextString()
                "ore" -> ore = reader.nextString()
                "metadata" -> metadata = reader.nextIntExact()
                else -> reader.skipValue()
            }
        }
        val item = Item.itemRegistry.getObject(requireNotNull(id)) as? Item
        val oreKey = requireNotNull(ore)
        if (item != null) {
            val stack = ItemStack(item, 1, metadata)
            if (
                OreDictionary.getOres(oreKey, false).none {
                    OreDictionary.itemMatches(it, stack, false)
                }
            ) {
                OreDictionary.registerOre(oreKey, stack)
            }
        }
    }
}
