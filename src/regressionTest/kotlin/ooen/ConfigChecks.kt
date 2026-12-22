package ooen

import com.gtnewhorizon.gtnhlib.config.ConfigurationManager
import java.io.File
import java.nio.file.Files
import net.minecraft.launchwrapper.Launch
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
    } finally {
        Launch.minecraftHome = previousHome
        tempHome.deleteRecursively()
    }
}
