package ooen.vita

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.core.data.Condition
import ooen.core.data.ConditionEvaluator
import ooen.core.data.DataDirectory
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextStringList
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.SummoningDoll
import ooen.fundamentum.extraSummoningFluids
import ooen.vessel.WITCH_WATER_NAME

private const val DIAMOND_DOLL_YIELD = 4
private const val EMERALD_DOLL_YIELD = 6

internal object Dolls {
    private val porcelain =
        Item()
            .setUnlocalizedName("ooen.porcelain_doll")
            .setTextureName("ooen_vita:porcelain_doll")
            .setCreativeTab(Fundamentum.creativeTab)

    fun register() {
        GameRegistry.registerItem(porcelain, "porcelain_doll")
        val clay = requireNotNull(GameRegistry.findItem("ooen_transmutatio", "porcelain_clay"))
        for ((gem, count) in
            listOf("gemDiamond" to DIAMOND_DOLL_YIELD, "gemEmerald" to EMERALD_DOLL_YIELD)) {
            GameRegistry.addRecipe(
                ShapedOreRecipe(
                    ItemStack(porcelain, count),
                    "PGP",
                    " P ",
                    "P P",
                    'P',
                    clay,
                    'G',
                    gem,
                )
            )
        }
        registerSummoning(
            "blazing_doll",
            setOf("lava"),
            "Blaze",
            Items.blaze_powder,
            "ooen_vita:blazing_doll",
        )
        registerSummoning(
            "creeping_doll",
            setOf(WITCH_WATER_NAME),
            "Enderman",
            "dyeBlack",
            "ooen_vita:creeping_doll",
        )
    }

    fun registerSummoning(
        id: String,
        fluids: Set<String>,
        entity: String,
        corner: Any,
        texture: String,
    ) {
        val doll =
            SummoningDoll(fluids, entity) { VitaConfig.features.enableSummoningDolls }
                .setUnlocalizedName("ooen.$id")
                .setTextureName(texture)
                .setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerItem(doll, id)
        extraSummoningFluids.addAll(fluids)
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
            StreamingJson.forEachObjectInArray(source) { _, reader ->
                var id: String? = null
                var disabled = false
                var conditions: List<Condition> = emptyList()
                var fluids: List<String>? = null
                var entity: String? = null
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "id" -> id = reader.nextString()
                        "disabled" -> disabled = reader.nextBoolean()
                        "conditions" -> conditions = ConditionEvaluator.readConditionList(reader)
                        "fluids" -> fluids = reader.nextStringList()
                        "entity" -> entity = reader.nextString()
                        else -> reader.skipValue()
                    }
                }
                if (conditions.isNotEmpty() && !ConditionEvaluator.evaluateAll(conditions)) {
                    return@forEachObjectInArray
                }
                val itemId = id ?: return@forEachObjectInArray
                val doll =
                    Item.itemRegistry.getObject(itemId) as? SummoningDoll
                        ?: return@forEachObjectInArray
                if (disabled) {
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
    }
}
