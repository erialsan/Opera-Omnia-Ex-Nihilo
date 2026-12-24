package ooen.materia

import com.gtnewhorizon.gtnhlib.util.ItemUtil
import com.gtnewhorizon.gtnhlib.util.data.ItemId
import cpw.mods.fml.common.Loader
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemBlock
import net.minecraft.item.ItemStack
import ooen.core.concreteOreStacks
import ooen.core.netheriteIngots
import thelm.jaopca.api.JAOPCAApi

internal enum class MetalForm(
    private val orePrefix: String,
    val texture: String,
) {
    INGOT("ingot", "ingot"),
    DUST("dust", "dust"),
    GRAVEL("ooenOreGravel", "ore_gravel"),
    SAND("ooenOreSand", "ore_sand"),
    POWDER("ooenOrePowder", "ore_dust"),
    SMALL_GRAVEL("ooenSmallOreGravel", "small_ore_gravel"),
    SMALL_SAND("ooenSmallOreSand", "small_ore_sand"),
    SMALL_POWDER("ooenSmallOrePowder", "small_ore_dust");

    fun oreKey(metal: String): String = "$orePrefix$metal"
}

internal object MetalCatalog {
    private var allowedMetals: Set<String> = emptySet()

    fun configure(whitelist: Set<String>) {
        allowedMetals = whitelist.toSet()
    }

    @JvmStatic fun names(): List<String> = allowedMetals.filter(::isAvailable).sorted()

    @JvmStatic
    fun candidates(
        metal: String,
        form: MetalForm,
    ): List<ItemStack> =
        if (isAvailable(metal)) materialStacks(metal, form).copies() else emptyList()

    private fun isAvailable(metal: String): Boolean =
        metal in allowedMetals &&
            (materialStacks(metal, MetalForm.INGOT).any() ||
                materialStacks(metal, MetalForm.DUST).any())

    private val builtInAliases = mapOf("Aluminum" to listOf("Aluminium"))

    private fun materialStacks(
        metal: String,
        form: MetalForm,
    ): Sequence<ItemStack> {
        val jaopcaAliases =
            if (MateriaConfig.enableJaopcaIntegration && Loader.isModLoaded("jaopca")) {
                JaopcaMetals.alternativeNames(metal)
            } else {
                emptyList()
            }
        val aliases = (builtInAliases[metal].orEmpty() + jaopcaAliases).distinct()
        val matches = stacks(sequenceOf(metal) + aliases.asSequence(), form)
        return if (metal == "Netherite" && form == MetalForm.INGOT) {
            matches.ifEmpty { netheriteIngots().asSequence().sortedWith(stackOrder) }
        } else {
            matches
        }
    }
}

// Keep references to the optional API out of MetalCatalog's class.
private object JaopcaMetals {
    fun alternativeNames(metal: String): List<String> =
        if (JAOPCAApi.initialized()) {
            JAOPCAApi.instance().getMaterial(metal)?.alternativeNames?.sorted().orEmpty()
        } else {
            emptyList()
        }
}

private val stackOrder =
    compareBy<ItemStack>(
        { if (it.item is OreFragment) 0 else 1 },
        {
            if (Item.itemRegistry.getNameForObject(it.item).orEmpty().startsWith("minecraft:")) {
                0
            } else {
                1
            }
        },
        { Item.itemRegistry.getNameForObject(it.item) },
        { it.itemDamage },
        { it.tagCompound?.toString().orEmpty() },
    )

private fun stacks(
    metals: Sequence<String>,
    form: MetalForm,
): Sequence<ItemStack> = metals.flatMap { metal ->
    concreteOreStacks(form.oreKey(metal))
        .filter {
            when (form) {
                // Forge registers both vanilla brick items under ingot keys.
                MetalForm.INGOT -> it.item != Items.brick && it.item != Items.netherbrick

                MetalForm.GRAVEL,
                MetalForm.SAND,
                MetalForm.POWDER -> it.item is MateriaOreBlockItem

                else -> it.item !is ItemBlock
            }
        }
        .sortedWith(stackOrder)
}

private fun Sequence<ItemStack>.copies(): List<ItemStack> =
    distinctBy { ItemId.createNoCopy(it.item, it.itemDamage, it.tagCompound) }
        .mapNotNull { ItemUtil.copyAmount(1, it) }
        .toList()
