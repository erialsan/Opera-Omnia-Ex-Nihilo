package ooen.materia

import com.gtnewhorizon.gtnhlib.blockstate.properties.IntegerBlockProperty
import com.gtnewhorizon.gtnhlib.blockstate.registry.BlockPropertyRegistry
import com.gtnewhorizon.gtnhlib.config.ConfigurationManager
import cpw.mods.fml.common.Loader
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import net.minecraftforge.common.config.Configuration
import ooen.Tags
import ooen.core.BundledJson
import ooen.core.COMMON_DEPENDENCIES
import ooen.core.OoenConfigRegistry
import ooen.core.data.RefResolver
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
    @Suppress("UnusedPrivateMember") // Forge invokes the instance factory reflectively.
    @JvmStatic
    @Mod.InstanceFactory
    private fun modInstance(): Materia = this

    private var registeredMetals = emptyList<String>()

    internal fun bindRefResolver() {
        RefResolver.metalResolver = { metalSpec, formName, tierMetals ->
            val form = MetalForm.valueOf(formName)
            val metals = if (metalSpec == "*") tierMetals else listOf(metalSpec)
            metals.mapNotNull { metal -> MetalCatalog.candidates(metal, form).firstOrNull() }
        }
    }

    @Suppress("DEPRECATION") // Keep GTNHLib 0.12.11+ compatibility for BlockPropertyRegistry.
    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        bindRefResolver()
        if (MateriaConfig.metalWhitelist.isEmpty()) {
            MateriaConfig.metalWhitelist = defaultMetalWhitelist()
        }
        OoenConfigRegistry.register("materia", MateriaConfig::class.java)
        BlockPropertyRegistry.registerProperty(
            OreBlock::class.java,
            IntegerBlockProperty.meta("form").map(listOf("gravel", "sand", "powder")),
        )
        val config = ConfigurationManager.getConfig(MateriaConfig::class.java)
        registeredMetals = configureMateriaMetals(config)
        if (config.hasChanged()) config.save()
        if (
            event.side.isClient &&
                MateriaConfig.enableJaopcaIntegration &&
                Loader.isModLoaded("jaopca")
        ) {
            JaopcaOreColors.register(registeredMetals)
        }
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun onLoadComplete(event: FMLLoadCompleteEvent) {
        // JAOPCA sorts after all mods and discovers its materials before load completion.
        MateriaOreItems.register(registeredMetals)
        val metals = MetalCatalog.names()
        LogManager.getLogger(MOD_ID).info("Materia metals: count={} names={}", metals.size, metals)
    }
}

internal fun defaultMetalWhitelist(): Array<String> =
    BundledJson.readArray("/ooen/materia/metal_whitelist.json").map { it.asString }.toTypedArray()

internal fun configureMateriaMetals(config: Configuration): List<String> {
    val defaults = defaultMetalWhitelist()
    val whitelist =
        config.getStringList(
            "metalWhitelist",
            MATERIALS_CATEGORY,
            defaults,
            "Metal names enabled for drops and processing. Names are case-sensitive.",
            null,
            "ooen_materia.config.metalWhitelist",
        )
    val savedExtras =
        config
            .get(
                MATERIALS_CATEGORY,
                "registeredExtraMetals",
                emptyArray<String>(),
                "Custom metal IDs retained for saved worlds. Keep this list when updating.",
            )
            .setShowInGui(false)
    val builtInNames = defaults.map(String::lowercase).toSet()
    val extras =
        validMetalNames((savedExtras.stringList + whitelist).asIterable())
            .filter { it.lowercase() !in builtInNames }
            .toTypedArray()
    if (!savedExtras.stringList.contentEquals(extras)) savedExtras.set(extras)
    MateriaConfig.registeredExtraMetals = extras

    val registered = defaults.toList() + extras
    val enabled = validMetalNames(whitelist.asIterable()).toSet()
    MetalCatalog.configure(registered.filterTo(mutableSetOf()) { it in enabled })
    return registered
}

private fun validMetalNames(names: Iterable<String>): List<String> {
    val validName = Regex("[A-Za-z0-9_.-]+")
    return names.map(String::trim).filter(validName::matches).distinctBy(String::lowercase)
}
