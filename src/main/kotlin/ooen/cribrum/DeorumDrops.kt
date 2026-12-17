package ooen.cribrum

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import ooen.core.concreteOreStacks
import ooen.fundamentum.Fundamentum

private data class PebbleMaterial(
    val name: String,
    val color: Int,
    val ore: String? = null,
)

@Suppress("MagicNumber") // RGB tints for the shared pebble sprite.
private val materials =
    listOf(
        PebbleMaterial("andesite", 0xA1A1A1, "stoneAndesite"),
        PebbleMaterial("diorite", 0xD7D7D7, "stoneDiorite"),
        PebbleMaterial("granite", 0xCF937B, "stoneGranite"),
        PebbleMaterial("deepslate", 0x7F7F83),
        PebbleMaterial("tuff", 0xA3A58C),
        PebbleMaterial("calcite", 0xEEEEDE),
        PebbleMaterial("blackstone", 0x676178),
        PebbleMaterial("basalt", 0x78747A),
    )

internal fun registerStonePebbles() {
    materials.forEach(::registerStonePebble)
}

private fun registerStonePebble(material: PebbleMaterial) {
    val (name, color, ore) = material
    val stone =
        ore?.let { concreteOreStacks(it).firstOrNull() }
            ?: GameRegistry.findBlock("etfuturum", name)?.let(::ItemStack)
    val blockStack = stone?.takeUnless { Block.getBlockFromItem(it.item) == Blocks.air } ?: return
    val id = "${name}_pebble"
    val pebble =
        object : Item() {
                @SideOnly(Side.CLIENT)
                override fun getColorFromItemStack(
                    stack: ItemStack,
                    pass: Int,
                ): Int = color
            }
            .setUnlocalizedName("ooen.$id")
            .setTextureName("ooen_cribrum:stone_pebble")
            .setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerItem(pebble, id)
    GameRegistry.addRecipe(blockStack.copy(), "PP", "PP", 'P', pebble)
    val source =
        when (name) {
            "deepslate",
            "blackstone" -> GameRegistry.findBlock("ooen_malleus", "crushed_$name")

            "basalt" -> GameRegistry.findBlock("ooen_malleus", "crushed_netherrack")

            else -> Blocks.dirt
        } ?: return
    SieveRecipes.addDrops(
        SieveRecipes.Input(source),
        listOf(SieveRecipes.Drop(listOf(ItemStack(pebble)), MeshTier.STRING, PEBBLE_CHANCE)),
    )
}

internal fun registerNyliumSpores() {
    val nylium = GameRegistry.findBlock("etfuturum", "nylium") ?: return
    val rack = GameRegistry.findBlock("ooen_malleus", "crushed_netherrack") ?: return
    for ((metadata, name) in listOf("crimson", "warped").withIndex()) {
        if (nylium.damageDropped(metadata) != metadata) continue
        val id = "${name}_nylium_spores"
        val spores =
            DirtConversionItem(
                nylium,
                id,
                "ooen_cribrum:mycelium_spores",
                Blocks.netherrack,
                metadata,
                if (metadata == 0) CRIMSON_TINT else WARPED_TINT,
            )
        GameRegistry.registerItem(spores, id)
        SieveRecipes.addDrops(
            SieveRecipes.Input(rack),
            listOf(SieveRecipes.Drop(listOf(ItemStack(spores)), MeshTier.FLINT, SPORE_CHANCE)),
        )
    }
}

private const val PEBBLE_CHANCE = 25.0
private const val SPORE_CHANCE = 8.0
private const val CRIMSON_TINT = 0xED7D83
private const val WARPED_TINT = 0x84E7DD
