package ooen.industria

import cpw.mods.fml.common.Loader
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.Tags
import ooen.core.COMMON_DEPENDENCIES
import ooen.core.OoenConfigRegistry
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.VanillaWood
import ooen.industria.rotation.registerRotaryMachines

@Mod(
    modid = "ooen_industria",
    name = "Opera Omnia Ex Nihilo: Industria",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies =
        "required-after:ooen_cribrum;required-after:modularui2@[2.4.4-1.7.10,);" +
            "after:CoFHCore;after:EnderIO;after:Botania;$COMMON_DEPENDENCIES",
    guiFactory = "ooen.industria.IndustriaGuiFactory",
)
object Industria {
    @Suppress("UnusedPrivateMember") // Forge invokes the instance factory reflectively.
    @JvmStatic
    @Mod.InstanceFactory
    private fun modInstance(): Industria = this

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        OoenConfigRegistry.register("industria", IndustriaConfig::class.java)
        registerRotaryMachines(event.side)
        val hasRf = Loader.isModLoaded("CoFHCore")
        val hasMana = Loader.isModLoaded("Botania")
        if (hasRf) {
            SieveUpgrade.entries.forEach(SieveUpgrade::register)
        } else if (hasMana) {
            SieveUpgrade.COMPRESSION.register()
        }
        if (hasRf) registerRfMachines(event)
        if (hasMana) registerManaSieve(event.side)
    }

    private fun registerRfMachines(event: FMLPreInitializationEvent) {
        val sieve =
            AutoMachineBlock("auto_sieve", ::AutoSieveTile).setCreativeTab(Fundamentum.creativeTab)
        val hammer =
            AutoMachineBlock("auto_hammer", ::AutoHammerTile)
                .setCreativeTab(Fundamentum.creativeTab)
        val compactor = AutoCompactorBlock().setCreativeTab(Fundamentum.creativeTab)
        registerCompactors(compactor)
        GameRegistry.registerBlock(sieve, "auto_sieve")
        GameRegistry.registerBlock(hammer, "auto_hammer")
        GameRegistry.registerTileEntity(AutoSieveTile::class.java, "ooen_industria:auto_sieve")
        GameRegistry.registerTileEntity(AutoHammerTile::class.java, "ooen_industria:auto_hammer")
        if (event.side.isClient) {
            AutoSieveRenderer.register(sieve, AutoSieveTile::class.java)
            AutoHammerRenderer.register(hammer, AutoHammerTile::class.java)
        }
        for (wood in VanillaWood.entries) {
            val manual = GameRegistry.findBlock("ooen_cribrum", "sieve${wood.suffix}") ?: continue
            registerRecipe(sieve, manual)
        }
        registerRecipe(hammer, Blocks.piston)
    }

    private fun registerCompactors(compactor: Block) {
        val rationing = AutoCompactorBlock(rationing = true).setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerBlock(compactor, COMPACTOR_ID)
        GameRegistry.registerBlock(rationing, RATIONING_COMPACTOR_ID)
        GameRegistry.registerTileEntity(
            AutoCompactorTile::class.java,
            "ooen_industria:$COMPACTOR_ID",
        )
        GameRegistry.registerTileEntity(
            RationingAutoCompactorTile::class.java,
            "ooen_industria:$RATIONING_COMPACTOR_ID",
        )
        GameRegistry.addRecipe(
            ShapedOreRecipe(
                ItemStack(compactor),
                "CIC",
                "IBI",
                "CIC",
                'C',
                Blocks.crafting_table,
                'I',
                "ingotIron",
                'B',
                "blockIron",
            )
        )
        GameRegistry.addRecipe(
            ShapedOreRecipe(
                ItemStack(rationing),
                " G ",
                "GCG",
                " G ",
                'G',
                "ingotGold",
                'C',
                compactor,
            )
        )
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun loadRecipes(event: FMLLoadCompleteEvent) {
        if (Loader.isModLoaded("EnderIO")) registerElectricalSteelNugget()
        val sieve = GameRegistry.findBlock("ooen_industria", "auto_sieve") ?: return
        val hammer = GameRegistry.findBlock("ooen_industria", "auto_hammer") ?: return
        registerMachineIntegrationRecipes(sieve, hammer)
    }

    private fun registerRecipe(
        machine: Block,
        center: Block,
    ) {
        GameRegistry.addShapedRecipe(
            ItemStack(machine),
            "IRI",
            "ISI",
            "IHI",
            'I',
            Items.iron_ingot,
            'R',
            Items.redstone,
            'S',
            center,
            'H',
            Blocks.hopper,
        )
    }
}
