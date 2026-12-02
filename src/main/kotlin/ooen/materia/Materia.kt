package ooen.materia

import cpw.mods.fml.client.event.ConfigChangedEvent.PostConfigChangedEvent
import cpw.mods.fml.common.FMLCommonHandler
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraftforge.common.config.Configuration
import ooen.BundledJson
import ooen.COMMON_DEPENDENCIES
import org.apache.logging.log4j.LogManager

internal const val MOD_ID = "ooen_materia"
internal const val MATERIALS_CATEGORY = "materials"

@Mod(
    modid = MOD_ID,
    name = "Opera Omnia Ex Nihilo: Materia",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies = "required-after:ooen_fundamentum;$COMMON_DEPENDENCIES",
    guiFactory = "ooen.materia.MateriaGuiFactory",
)
object Materia {
    @JvmStatic @Mod.InstanceFactory private fun modInstance(): Materia = this

    internal lateinit var config: Configuration
        private set

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        val defaults =
            BundledJson.readArray("/ooen/materia/metal_whitelist.json")
                .map { it.asString }
                .toTypedArray()
        config = Configuration(event.suggestedConfigurationFile)
        val whitelist =
            config.getStringList(
                "metalWhitelist",
                MATERIALS_CATEGORY,
                defaults,
                "JAOPCA material names allowed in Materia. Names are case-sensitive.",
                null,
                "ooen_materia.config.metalWhitelist",
            )
        val metals =
            if (whitelist.toSet() == defaults.toSet() - "Zinc") {
                config.getCategory(MATERIALS_CATEGORY)["metalWhitelist"]?.set(defaults)
                defaults
            } else {
                whitelist
            }
        MetalCatalog.configure(metals)
        val category = config.getCategory(MATERIALS_CATEGORY)
        category.setLanguageKey("ooen_materia.config.materials")
        category.setRequiresMcRestart(true)
        if (config.hasChanged()) config.save()
        if (event.side.isClient) FMLCommonHandler.instance().bus().register(this)
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    fun saveConfig(event: PostConfigChangedEvent) {
        if (event.modID == MOD_ID) config.save()
    }

    @Mod.EventHandler
    fun onLoadComplete(event: FMLLoadCompleteEvent) {
        // JAOPCA sorts after all mods and discovers its materials before load completion.
        MateriaOreItems.register()
        val metals = MetalCatalog.names()
        LogManager.getLogger(MOD_ID).info("Materia metals: count={} names={}", metals.size, metals)
    }
}
