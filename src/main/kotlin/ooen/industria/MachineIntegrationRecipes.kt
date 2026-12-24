package ooen.industria

import cpw.mods.fml.common.Loader
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.core.concreteOreStacks
import ooen.fundamentum.Fundamentum

private const val ENDER_IO = "EnderIO"
private const val ELECTRICAL_STEEL = "ingotElectricalSteel"
private const val ELECTRICAL_NUGGET = "nuggetElectricalSteel"
private const val ELECTRUM_GEAR_METADATA = 135
private const val NUGGETS_PER_INGOT = 9
private const val PULSATING_CRYSTAL_METADATA = 7

internal fun registerElectricalSteelNuggetItem(): Item {
    GameRegistry.findItem("ooen_industria", "electrical_steel_nugget")?.let {
        return it
    }
    val nugget =
        Item()
            .setUnlocalizedName("ooen.electrical_steel_nugget")
            .setTextureName("ooen_materia:small_ore_gravel_template")
    GameRegistry.registerItem(nugget, "electrical_steel_nugget")
    OreDictionary.registerOre(ELECTRICAL_NUGGET, nugget)
    return nugget
}

internal fun registerElectricalSteelNuggetRecipes() {
    val nugget = GameRegistry.findItem("ooen_industria", "electrical_steel_nugget") ?: return
    val hasOtherNugget = concreteOreStacks(ELECTRICAL_NUGGET).any { it.item !== nugget }
    if (hasOtherNugget) return
    val ingot = GameRegistry.findItem(ENDER_IO, "itemAlloy") ?: return
    nugget.setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.addShapelessRecipe(ItemStack(nugget, NUGGETS_PER_INGOT), ItemStack(ingot))
    GameRegistry.addRecipe(
        ShapedOreRecipe(ItemStack(ingot), "NNN", "NNN", "NNN", 'N', ELECTRICAL_NUGGET)
    )
}

internal fun registerElectricalSteelNugget() {
    registerElectricalSteelNuggetItem()
    registerElectricalSteelNuggetRecipes()
}

internal fun registerMachineIntegrationRecipes(
    sieve: Block,
    hammer: Block,
) {
    val mesh = GameRegistry.findItem("ooen_cribrum", "string_mesh") ?: return
    if (Loader.isModLoaded("ThermalFoundation")) {
        // Thermal Foundation can provide the gear without an OreDictionary entry.
        val gear =
            if (available("gearElectrum")) {
                "gearElectrum"
            } else {
                GameRegistry.findItem("ThermalFoundation", "material")?.let {
                    ItemStack(it, 1, ELECTRUM_GEAR_METADATA)
                }
            }
        if (gear != null) addSieveRecipe(sieve, ItemStack(mesh), "ingotInvar", gear, "nuggetInvar")
        addHammerRecipe(hammer, "ingotInvar")
        addUpgradeRecipe(SieveUpgrade.SPEED, "nuggetElectrum", "ingotInvar", "dustPyrotheum")
        addUpgradeRecipe(SieveUpgrade.FORTUNE, "nuggetElectrum", "ingotInvar", "gemDiamond")
    }
    if (Loader.isModLoaded(ENDER_IO)) {
        GameRegistry.findItem(ENDER_IO, "itemMachinePart")?.let { chassis ->
            addSieveRecipe(
                sieve,
                ItemStack(mesh),
                ELECTRICAL_STEEL,
                ItemStack(chassis),
                ELECTRICAL_NUGGET,
            )
        }
        addHammerRecipe(hammer, "ingotDarkSteel")
        val nugget =
            listOf("nuggetVibrantAlloy", "itemVibrantNugget").firstOrNull { available(it) }
                ?: return
        val crystal =
            concreteOreStacks("itemPulsatingCrystal").firstOrNull()
                ?: GameRegistry.findItem(ENDER_IO, "itemMaterial")?.let {
                    ItemStack(it, 1, PULSATING_CRYSTAL_METADATA)
                }
        if (crystal != null) {
            addUpgradeRecipe(
                SieveUpgrade.SPEED,
                nugget,
                "ingotRedstoneAlloy",
                crystal,
            )
        }
        addUpgradeRecipe(SieveUpgrade.FORTUNE, nugget, "ingotRedstoneAlloy", "gemDiamond")
    }
}

private fun addSieveRecipe(
    sieve: Block,
    mesh: ItemStack,
    frame: String,
    core: Any,
    foot: String,
) {
    if (!available(frame, core, foot)) return
    GameRegistry.addRecipe(
        ShapedOreRecipe(
            ItemStack(sieve),
            "FMF",
            "FCF",
            "N N",
            'F',
            frame,
            'M',
            mesh,
            'C',
            core,
            'N',
            foot,
        )
    )
}

private fun addHammerRecipe(
    hammer: Block,
    frame: String,
) {
    if (!available(frame)) return
    GameRegistry.addRecipe(
        ShapedOreRecipe(
            ItemStack(hammer),
            "FPF",
            "FWF",
            "FAF",
            'F',
            frame,
            'P',
            Blocks.piston,
            'W',
            Blocks.heavy_weighted_pressure_plate,
            'A',
            Blocks.anvil,
        )
    )
}

private fun addUpgradeRecipe(
    upgrade: SieveUpgrade,
    corner: String,
    cross: String,
    center: Any,
) {
    if (!available(corner, cross, center)) return
    GameRegistry.addRecipe(
        ShapedOreRecipe(
            ItemStack(upgrade.item, 2),
            "ABA",
            "BCB",
            "ABA",
            'A',
            corner,
            'B',
            cross,
            'C',
            center,
        )
    )
}

private fun available(vararg ingredients: Any): Boolean = ingredients.all {
    it !is String || concreteOreStacks(it).any()
}
