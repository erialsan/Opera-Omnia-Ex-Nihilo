package ooen.industria

import cpw.mods.fml.common.FMLCommonHandler
import cpw.mods.fml.common.Loader
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.gameevent.PlayerEvent
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import ooen.Tags
import ooen.client.OpenBlockRenderer
import ooen.core.COMMON_DEPENDENCIES
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.OoenConfigRegistry
import ooen.fundamentum.Fundamentum
import ooen.industria.rotation.RotaryBlock
import ooen.industria.rotation.RotaryPart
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
        FMLCommonHandler.instance().bus().register(IndustriaAchievementEvents)
        if (event.side.isClient) OpenBlockRenderer.registerModels("ooen_industria")
        registerRotaryMachines(event.side)
        val hasRf = Loader.isModLoaded("CoFHCore")
        val hasMana = Loader.isModLoaded("Botania")
        if (hasRf) {
            SieveUpgrade.entries.forEach(SieveUpgrade::register)
        } else if (hasMana) {
            SieveUpgrade.COMPRESSION.register()
        }
        if (hasRf) registerRfMachines(event)
        if (hasMana) registerManaSieve()
        if (Loader.isModLoaded("EnderIO")) registerElectricalSteelNuggetItem()
    }

    private fun registerRfMachines(event: FMLPreInitializationEvent) {
        val sieve =
            AutoMachineBlock("auto_sieve", ::AutoSieveTile, outline = AUTO_SIEVE_OUTLINE)
                .setCreativeTab(Fundamentum.creativeTab)
        val hammer =
            AutoMachineBlock("auto_hammer", ::AutoHammerTile, customRenderer = true)
                .setCreativeTab(Fundamentum.creativeTab)
        val compactor = AutoCompactorBlock().setCreativeTab(Fundamentum.creativeTab)
        registerCompactors(compactor)
        GameRegistry.registerBlock(sieve, "auto_sieve")
        GameRegistry.registerBlock(hammer, "auto_hammer")
        GameRegistry.registerTileEntity(AutoSieveTile::class.java, "ooen_industria:auto_sieve")
        GameRegistry.registerTileEntity(AutoHammerTile::class.java, "ooen_industria:auto_hammer")
        if (event.side.isClient) {
            AutoHammerRenderer.register(hammer, AutoHammerTile::class.java)
        }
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
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun loadRecipes(event: FMLLoadCompleteEvent) {
        if (Loader.isModLoaded("EnderIO")) registerElectricalSteelNuggetRecipes()
        val sieve = GameRegistry.findBlock("ooen_industria", "auto_sieve") ?: return
        val hammer = GameRegistry.findBlock("ooen_industria", "auto_hammer") ?: return
        registerMachineIntegrationRecipes(sieve, hammer)
    }
}

private object IndustriaAchievementEvents {
    @SubscribeEvent
    fun onItemCrafted(event: PlayerEvent.ItemCraftedEvent) {
        val item = event.crafting?.item ?: return
        val rotary = Block.getBlockFromItem(item) as? RotaryBlock ?: return
        when (rotary.part) {
            RotaryPart.WHEEL -> OoenAchievements.grant(event.player, OoenAchievement.WATERWHEEL)

            RotaryPart.GRINDER,
            RotaryPart.SIFTER -> {
                OoenAchievements.grant(event.player, OoenAchievement.ROTARY_MACHINE)
            }

            RotaryPart.AXLE -> Unit
        }
    }
}
