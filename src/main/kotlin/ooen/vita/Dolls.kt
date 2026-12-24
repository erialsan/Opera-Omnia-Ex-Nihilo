package ooen.vita

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.core.data.DataDirectory
import ooen.core.data.EntryHeader
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextStringList
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.SummoningDoll
import ooen.fundamentum.extraSummoningFluids
import ooen.vessel.WITCH_WATER_NAME

internal object Dolls {
    private val porcelain =
        Item()
            .setUnlocalizedName("ooen.porcelain_doll")
            .setTextureName("ooen_vita:porcelain_doll")
            .setCreativeTab(Fundamentum.creativeTab)

    fun register() {
        GameRegistry.registerItem(porcelain, "porcelain_doll")
        registerSummoningItem("blazing_doll", setOf("lava"), "Blaze", "ooen_vita:blazing_doll")
        registerSummoningItem(
            "creeping_doll",
            setOf(WITCH_WATER_NAME),
            "Enderman",
            "ooen_vita:creeping_doll",
        )
    }

    internal fun registerSummoningItem(
        id: String,
        fluids: Set<String>,
        entity: String,
        texture: String,
    ): Item {
        val doll =
            SummoningDoll(fluids, entity) { VitaConfig.features.enableSummoningDolls }
                .setUnlocalizedName("ooen.$id")
                .setTextureName(texture)
                .setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerItem(doll, id)
        extraSummoningFluids.addAll(fluids)
        return doll
    }

    fun registerSummoning(
        id: String,
        fluids: Set<String>,
        entity: String,
        corner: Any,
        texture: String,
    ) {
        val doll = registerSummoningItem(id, fluids, entity, texture)
        GameRegistry.addRecipe(
            ShapedOreRecipe(
                ItemStack(doll),
                "CRC",
                "GPG",
                "CWC",
                'C',
                corner,
                'R',
                "dustRedstone",
                'G',
                "dustGlowstone",
                'P',
                porcelain,
                'W',
                Items.nether_wart,
            )
        )
    }

    fun loadCustomizations() {
        for (source in
            DataDirectory.directorySources(
                "registries/dolls",
                listOf("/ooen/defaults/registries/dolls.json"),
            )) {
            StreamingJson.forEachObjectInArray(source) { _, reader -> applyDollEntry(reader) }
        }
    }

    private fun applyDollEntry(reader: com.google.gson.stream.JsonReader) {
        val header = EntryHeader()
        var fluids: List<String>? = null
        var entity: String? = null
        while (reader.hasNext()) {
            val name = reader.nextName()
            if (header.tryReadField(name, reader)) continue
            when (name) {
                "fluids" -> fluids = reader.nextStringList()
                "entity" -> entity = reader.nextString()
                else -> reader.skipValue()
            }
        }
        val conditionsPass =
            header.conditions.isEmpty() ||
                ooen.core.data.ConditionEvaluator.evaluateAll(header.conditions)
        val doll =
            if (conditionsPass) {
                header.id?.let { Item.itemRegistry.getObject(it) as? SummoningDoll }
            } else {
                null
            } ?: return
        if (header.disabled) {
            doll.fluids = emptySet()
        } else {
            fluids?.let {
                val set = it.toSet()
                doll.fluids = set
                extraSummoningFluids.addAll(set)
            }
            entity?.let { doll.entityName = it }
        }
    }
}
