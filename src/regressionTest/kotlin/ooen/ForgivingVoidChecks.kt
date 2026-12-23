package ooen

import ooen.genesis.ForgivingVoid
import ooen.genesis.GenesisConfig

internal fun checkForgivingVoid() {
    val defaults = ForgivingVoid { GenesisConfig.ForgivingVoidSettings() }
    check(defaults.enabled)
    check(defaults.isEnabledForDimension(0))
    check(defaults.isEnabledForDimension(-1))
    check(defaults.isEnabledForDimension(1))
    check(defaults.isEnabledForDimension(7))
    check(defaults.landingDamage(20f) == 19f)
    check(defaults.landingDamage(10f) == 19f)

    val customSettings =
        GenesisConfig.ForgivingVoidSettings().apply {
            enabled = false
            damageOnFall = 19
            preventDeath = true
            triggerInNether = false
            dimensionBlacklist = intArrayOf(7, 42)
        }
    val custom = ForgivingVoid { customSettings }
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

    val whitelistSettings =
        GenesisConfig.ForgivingVoidSettings().apply {
            enabled = false
            damageOnFall = 0
            preventDeath = true
            triggerInNether = false
            dimensionBlacklist = intArrayOf(7, 42)
            dimensionBlacklistIsWhitelist = true
        }
    val whitelist = ForgivingVoid { whitelistSettings }
    check(whitelist.isEnabledForDimension(0))
    check(!whitelist.isEnabledForDimension(-1))
    check(whitelist.isEnabledForDimension(7))
    check(!whitelist.isEnabledForDimension(99))
    check(whitelist.landingDamage(20f) == 0f)
}
