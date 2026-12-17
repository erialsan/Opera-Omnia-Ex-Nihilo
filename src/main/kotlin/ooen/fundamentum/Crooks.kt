package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.Item.ToolMaterial
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.core.concreteOreStacks

private const val STONE_CROOK_DURABILITY = 128
private const val BONE_CROOK_DURABILITY = 200
private const val IRON_CROOK_DURABILITY = 256
private const val GOLD_CROOK_DURABILITY = 32
private const val DIAMOND_CROOK_DURABILITY = 2048
private const val CLAY_CROOK_DURABILITY = 256
private const val STONE_VARIANT_DURABILITY = 512
private const val BLAZE_CROOK_DURABILITY = 1024

private const val CLAY_CROOK_SPEED = 4f
private const val STONE_VARIANT_SPEED = 6f
private const val BONE_CROOK_SPEED = 8f
private const val BLAZE_CROOK_SPEED = 8f
private const val FIRING_XP = 0.1f

private data class CrookSpec(
    val id: String,
    val durability: Int,
    val speed: Float,
    val material: () -> ItemStack,
    val craftable: Boolean = true,
)

private data class OptionalCrookSpec(
    val id: String,
    val etFuturumItem: String,
    val ore: String,
)

private class CatalogCrook(
    durability: Int,
    speed: Float,
    private val repairMaterial: ItemStack,
) : Crook(durability, speed) {
    override fun getIsRepairable(
        tool: ItemStack,
        ingredient: ItemStack,
    ): Boolean = OreDictionary.itemMatches(repairMaterial, ingredient, false)
}

internal object Crooks {
    private val baseSpecs =
        listOf(
            CrookSpec(
                "bone_crook",
                BONE_CROOK_DURABILITY,
                BONE_CROOK_SPEED,
                { ItemStack(Items.bone) },
            ),
            CrookSpec(
                "stone_crook",
                STONE_CROOK_DURABILITY,
                ToolMaterial.STONE.efficiencyOnProperMaterial,
                { ItemStack(Blocks.stone) },
            ),
            CrookSpec(
                "iron_crook",
                IRON_CROOK_DURABILITY,
                ToolMaterial.IRON.efficiencyOnProperMaterial,
                { ItemStack(Items.iron_ingot) },
            ),
            CrookSpec(
                "gold_crook",
                GOLD_CROOK_DURABILITY,
                ToolMaterial.GOLD.efficiencyOnProperMaterial,
                { ItemStack(Items.gold_ingot) },
            ),
            CrookSpec(
                "diamond_crook",
                DIAMOND_CROOK_DURABILITY,
                ToolMaterial.EMERALD.efficiencyOnProperMaterial,
                { ItemStack(Items.diamond) },
            ),
            CrookSpec(
                "clay_crook",
                CLAY_CROOK_DURABILITY,
                CLAY_CROOK_SPEED,
                { ItemStack(Items.clay_ball) },
                craftable = false,
            ),
            CrookSpec(
                "netherrack_crook",
                STONE_VARIANT_DURABILITY,
                STONE_VARIANT_SPEED,
                { ItemStack(Blocks.netherrack) },
            ),
            CrookSpec(
                "blaze_crook",
                BLAZE_CROOK_DURABILITY,
                BLAZE_CROOK_SPEED,
                { ItemStack(Items.blaze_rod) },
            ),
        )

    private val optionalSpecs =
        listOf(
            OptionalCrookSpec("purpur_crook", "popped_chorus_fruit", "foodChorusFruitPopped"),
            OptionalCrookSpec("prismarine_crook", "prismarine_shard", "gemPrismarine"),
        )

    fun registerBase(woodenCrook: Item? = null) {
        if (woodenCrook != null) {
            GameRegistry.registerItem(woodenCrook, "crook")
            registerRecipe(woodenCrook, Items.stick)
            CompressedCrook.register(woodenCrook)
        }
        for (spec in baseSpecs) {
            if (isRegistered(spec.id)) continue
            val material = spec.material()
            val crook = registerCrook(spec.id, spec.durability, spec.speed, material)
            if (spec.craftable) registerRecipe(crook, material)
        }
        if (!isRegistered("unfired_clay_crook")) {
            val clay = GameRegistry.findItem("ooen_fundamentum", "clay_crook") ?: return
            val unfired = Item().setMaxStackSize(1)
            registerItem(unfired, "unfired_clay_crook")
            registerRecipe(unfired, Items.clay_ball)
            GameRegistry.addSmelting(unfired, ItemStack(clay), FIRING_XP)
        }
    }

    fun registerOptional() {
        for (spec in optionalSpecs.filterNot { isRegistered(it.id) }) {
            val material =
                GameRegistry.findItem("etfuturum", spec.etFuturumItem)?.let(::ItemStack)
                    ?: concreteOreStacks(spec.ore).firstOrNull()
                    ?: continue
            val crook =
                registerCrook(spec.id, STONE_VARIANT_DURABILITY, STONE_VARIANT_SPEED, material)
            registerRecipe(crook, material)
        }
    }

    private fun isRegistered(id: String): Boolean =
        GameRegistry.findItem("ooen_fundamentum", id) != null

    private fun registerCrook(
        id: String,
        durability: Int,
        speed: Float,
        material: ItemStack,
    ): Crook = CatalogCrook(durability, speed, material).also { registerItem(it, id) }

    private fun registerItem(
        item: Item,
        id: String,
    ) {
        item
            .setUnlocalizedName("ooen.$id")
            .setTextureName("ooen_fundamentum:$id")
            .setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerItem(item, id)
    }

    private fun registerRecipe(
        item: Item,
        material: Any,
    ) {
        GameRegistry.addRecipe(ShapedOreRecipe(ItemStack(item), "MM", " M", " M", 'M', material))
    }
}
