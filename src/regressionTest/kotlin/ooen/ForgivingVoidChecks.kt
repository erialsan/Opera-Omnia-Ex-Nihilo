package ooen

import java.nio.file.Files
import net.minecraftforge.common.config.Configuration
import ooen.genesis.FORGIVING_VOID_CATEGORY
import ooen.genesis.ForgivingVoid

internal fun checkForgivingVoid() {
    val file = Files.createTempFile("ooen-forgiving-void-regression", ".cfg").toFile()
    try {
        val defaults = ForgivingVoid(Configuration(file))
        check(defaults.enabled)
        check(defaults.isEnabledForDimension(0))
        check(defaults.isEnabledForDimension(-1))
        check(defaults.isEnabledForDimension(1))
        check(defaults.isEnabledForDimension(7))
        check(defaults.landingDamage(20f) == 19f)
        check(defaults.landingDamage(10f) == 19f)

        val customConfig = Configuration(file)
        customConfig.get(FORGIVING_VOID_CATEGORY, "enabled", true).set(false)
        customConfig.get(FORGIVING_VOID_CATEGORY, "damageOnFall", 19).set(19)
        customConfig.get(FORGIVING_VOID_CATEGORY, "preventDeath", false).set(true)
        customConfig.get(FORGIVING_VOID_CATEGORY, "triggerInNether", true).set(false)
        customConfig
            .get(FORGIVING_VOID_CATEGORY, "dimensionBlacklist", IntArray(0))
            .set(intArrayOf(7, 42))
        val custom = ForgivingVoid(customConfig)
        check(!custom.enabled)
        check(custom.isEnabledForDimension(0))
        check(!custom.isEnabledForDimension(-1))
        check(custom.isEnabledForDimension(1))
        check(!custom.isEnabledForDimension(7))
        check(!custom.isEnabledForDimension(42))
        check(custom.isEnabledForDimension(99))
        check(custom.landingDamage(20f) == 19f)
        check(custom.landingDamage(10f) == 9f)
        check(custom.landingDamage(1f) == 0f)
        check(custom.landingDamage(0.5f) == 0f)

        customConfig.get(FORGIVING_VOID_CATEGORY, "dimensionBlacklistIsWhitelist", false).set(true)
        customConfig.get(FORGIVING_VOID_CATEGORY, "damageOnFall", 19).set(0)
        val whitelist = ForgivingVoid(customConfig)
        check(whitelist.isEnabledForDimension(0))
        check(!whitelist.isEnabledForDimension(-1))
        check(whitelist.isEnabledForDimension(7))
        check(!whitelist.isEnabledForDimension(99))
        check(whitelist.landingDamage(20f) == 0f)
    } finally {
        file.delete()
    }
}
