package ooen

import com.gtnewhorizon.gtnhlib.config.Config
import com.gtnewhorizon.gtnhlib.config.ConfigurationManager
import java.io.File
import java.nio.file.Files
import net.minecraft.launchwrapper.Launch
import net.minecraftforge.common.config.ConfigCategory
import ooen.compressio.CompressioConfig
import ooen.core.OoenConfigRegistry
import ooen.cribrum.CribrumConfig
import ooen.fundamentum.FundamentumConfig
import ooen.genesis.GenesisConfig
import ooen.industria.IndustriaConfig
import ooen.malleus.MalleusConfig
import ooen.materia.MateriaConfig
import ooen.nexus.NexusConfig
import ooen.transmutatio.TransmutatioConfig
import ooen.vita.VitaConfig

internal fun checkUnifiedConfigs() {
    val previousHome = Launch.minecraftHome
    val tempHome = Files.createTempDirectory("ooen-config-regression").toFile()
    try {
        Launch.minecraftHome = tempHome
        val modules =
            listOf(
                "fundamentum" to FundamentumConfig::class.java,
                "materia" to MateriaConfig::class.java,
                "cribrum" to CribrumConfig::class.java,
                "malleus" to MalleusConfig::class.java,
                "transmutatio" to TransmutatioConfig::class.java,
                "industria" to IndustriaConfig::class.java,
                "compressio" to CompressioConfig::class.java,
                "vita" to VitaConfig::class.java,
                "genesis" to GenesisConfig::class.java,
                "nexus" to NexusConfig::class.java,
            )
        for ((name, configClass) in modules) {
            OoenConfigRegistry.register(name, configClass)
            checkNotNull(ConfigurationManager.getConfig(configClass)) {
                "GTNHLib did not create config for $name"
            }
        }
        val configDir = File(tempHome, "config/ooen")
        for (filename in
            listOf(
                "general.cfg",
                "materia.cfg",
                "cribrum.cfg",
                "malleus.cfg",
                "transmutatio.cfg",
                "industria.cfg",
                "compressio.cfg",
                "vita.cfg",
                "genesis.cfg",
                "nexus.cfg",
            )) {
            check(File(configDir, filename).isFile) { "Missing config file: $filename" }
        }
        check(OoenConfigRegistry.get("cribrum.sieve.sieveRange") == 2)
        check(OoenConfigRegistry.get("fundamentum.barrel.compostCapacity") == 8)
        check(OoenConfigRegistry.get("transmutatio.crucible.porcelainCapacity") == 4_000)
        check(OoenConfigRegistry.get("malleus.hammerDigSpeed") == 4.0f)
        check(OoenConfigRegistry.get("nexus.replaceMachineCrushingRecipes") == true)
        check(OoenConfigRegistry.get("unknown.field") == null)
        checkConfigMetadataAndLangKeys(modules)
    } finally {
        Launch.minecraftHome = previousHome
        tempHome.deleteRecursively()
    }
}

private fun checkConfigMetadataAndLangKeys(modules: List<Pair<String, Class<*>>>) {
    val transmutatio = ConfigurationManager.getConfig(TransmutatioConfig::class.java)
    check(transmutatio.getCategory("crucible").requiresMcRestart()) {
        "TransmutatioConfig.crucible must propagate RequiresMcRestart from oreBlockMeltAmount"
    }
    check(
        TransmutatioConfig.CrucibleSettings::class
            .java
            .getDeclaredField("oreBlockMeltAmount")
            .isAnnotationPresent(Config.RequiresMcRestart::class.java)
    )
    val genesis = ConfigurationManager.getConfig(GenesisConfig::class.java)
    check(genesis.getCategory("world").requiresWorldRestart()) {
        "GenesisConfig.world must require world restart"
    }

    val missing = mutableListOf<String>()
    for ((_, configClass) in modules) {
        val modid = checkNotNull(configClass.getAnnotation(Config::class.java)).modid
        val config = ConfigurationManager.getConfig(configClass)
        val keys = linkedSetOf<String>()
        fun collect(category: ConfigCategory) {
            if (category.qualifiedName.isNotEmpty()) {
                keys += category.languagekey
            }
            for (prop in category.values) {
                keys += prop.languageKey
            }
            for (child in category.children) {
                collect(child)
            }
        }
        for (name in config.categoryNames) {
            val cat = config.getCategory(name)
            if (!cat.isChild) collect(cat)
        }
        for (locale in listOf("en_US", "ja_JP")) {
            val path = "/assets/$modid/lang/$locale.lang"
            val langKeys =
                requireNotNull(RegressionTests::class.java.getResourceAsStream(path)) {
                        "Missing lang file: $path"
                    }
                    .bufferedReader()
                    .useLines { lines ->
                        lines
                            .mapNotNull { line ->
                                val idx = line.indexOf('=')
                                if (idx > 0 && !line.startsWith('#')) line.substring(0, idx)
                                else null
                            }
                            .toSet()
                    }
            for (key in keys) {
                if (key !in langKeys) missing += "$modid/$locale: $key"
            }
        }
    }
    check(missing.isEmpty()) {
        "Missing config lang keys (${missing.size}):\n" + missing.joinToString("\n")
    }
}
