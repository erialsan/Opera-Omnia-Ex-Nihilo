package ooen.genesis

import cpw.mods.fml.common.eventhandler.EventPriority
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.gameevent.TickEvent
import cpw.mods.fml.relauncher.Side
import net.minecraft.block.material.Material
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.network.NetHandlerPlayServer
import net.minecraft.potion.Potion
import net.minecraft.potion.PotionEffect
import net.minecraft.util.DamageSource
import net.minecraftforge.common.config.Configuration
import net.minecraftforge.event.entity.living.LivingFallEvent

internal const val FORGIVING_VOID_CATEGORY = "forgivingVoid"
private const val VOID_FALL_FLAG = "ooen_genesis:forgiving_void_fall"
private const val MIN_TRIGGER_AT_Y = -64
private const val DEFAULT_TRIGGER_AT_Y = -32
private const val DEFAULT_DAMAGE_ON_FALL = 19
private const val MIN_FALLING_HEIGHT = 256
private const val DEFAULT_FALLING_HEIGHT = 300
private const val MAX_FALLING_HEIGHT = 4096
private const val BLINDNESS_TICKS = 60
private const val BLINDNESS_AMPLIFIER = 3

internal class ForgivingVoid
private constructor(private val settings: () -> GenesisConfig.ForgivingVoidSettings) {
    constructor() : this({ GenesisConfig.forgivingVoid })

    constructor(
        config: Configuration
    ) : this(
        settings =
            GenesisConfig.ForgivingVoidSettings()
                .apply {
                    enabled =
                        config.getBoolean(
                            "enabled",
                            FORGIVING_VOID_CATEGORY,
                            true,
                            "Teleport players falling into the void back into the sky.",
                        )
                    triggerAtY =
                        config.getInt(
                            "triggerAtY",
                            FORGIVING_VOID_CATEGORY,
                            DEFAULT_TRIGGER_AT_Y,
                            MIN_TRIGGER_AT_Y,
                            0,
                            "The Y level at which Forgiving Void sends the player back into the sky.",
                        )
                    fallingHeight =
                        config.getInt(
                            "fallingHeight",
                            FORGIVING_VOID_CATEGORY,
                            DEFAULT_FALLING_HEIGHT,
                            MIN_FALLING_HEIGHT,
                            MAX_FALLING_HEIGHT,
                            "The Y level from which the player falls after being rescued from the void.",
                        )
                    damageOnFall =
                        config.getInt(
                            "damageOnFall",
                            FORGIVING_VOID_CATEGORY,
                            DEFAULT_DAMAGE_ON_FALL,
                            0,
                            Int.MAX_VALUE,
                            "The amount of fall damage applied when landing after a void rescue.",
                        )
                    preventDeath =
                        config.getBoolean(
                            "preventDeath",
                            FORGIVING_VOID_CATEGORY,
                            false,
                            "Limit landing damage after a void rescue to leave at least half a heart.",
                        )
                    triggerInOverworld =
                        config.getBoolean(
                            "triggerInOverworld",
                            FORGIVING_VOID_CATEGORY,
                            true,
                            "Enable Forgiving Void in the Overworld (dimension 0).",
                        )
                    triggerInNether =
                        config.getBoolean(
                            "triggerInNether",
                            FORGIVING_VOID_CATEGORY,
                            true,
                            "Enable Forgiving Void in the Nether (dimension -1).",
                        )
                    triggerInEnd =
                        config.getBoolean(
                            "triggerInEnd",
                            FORGIVING_VOID_CATEGORY,
                            true,
                            "Enable Forgiving Void in the End (dimension 1).",
                        )
                    dimensionBlacklist =
                        config
                            .get(
                                FORGIVING_VOID_CATEGORY,
                                "dimensionBlacklist",
                                IntArray(0),
                                "Additional dimension IDs excluded from Forgiving Void; " +
                                    "vanilla dimension flags take priority.",
                            )
                            .intList
                    dimensionBlacklistIsWhitelist =
                        config.getBoolean(
                            "dimensionBlacklistIsWhitelist",
                            FORGIVING_VOID_CATEGORY,
                            false,
                            "Treat dimensionBlacklist as a whitelist; vanilla dimension flags still take priority.",
                        )
                }
                .let { snapshot -> { snapshot } }
    )

    internal val enabled: Boolean
        get() = settings().enabled

    private val triggerAtY: Int
        get() = settings().triggerAtY

    private val fallingHeight: Int
        get() = settings().fallingHeight

    private val damageOnFall: Int
        get() = settings().damageOnFall

    private val preventDeath: Boolean
        get() = settings().preventDeath

    private val triggerInOverworld: Boolean
        get() = settings().triggerInOverworld

    private val triggerInNether: Boolean
        get() = settings().triggerInNether

    private val triggerInEnd: Boolean
        get() = settings().triggerInEnd

    private val dimensionBlacklist: IntArray
        get() = settings().dimensionBlacklist

    private val dimensionBlacklistIsWhitelist: Boolean
        get() = settings().dimensionBlacklistIsWhitelist

    internal fun isEnabledForDimension(dimension: Int): Boolean =
        when (dimension) {
            0 -> triggerInOverworld
            -1 -> triggerInNether
            1 -> triggerInEnd
            else -> dimensionBlacklistIsWhitelist == (dimension in dimensionBlacklist)
        }

    internal fun landingDamage(health: Float): Float {
        val base = damageOnFall.toFloat()
        return if (preventDeath && health - base <= 0f) {
            (health - 1f).coerceAtLeast(0f)
        } else {
            base
        }
    }

    @SubscribeEvent
    fun onPlayerTick(event: TickEvent.PlayerTickEvent) {
        if (!enabled || event.side != Side.SERVER || event.phase != TickEvent.Phase.START) return
        val player = event.player as? EntityPlayerMP ?: return
        val connection = player.playerNetServerHandler ?: return
        if (!player.isEntityAlive) return

        val inVoid = player.posY < triggerAtY && player.prevPosY < triggerAtY
        if (inVoid && isEnabledForDimension(player.dimension)) {
            rescueFromVoid(player, connection)
        } else if (player.entityData.getBoolean(VOID_FALL_FLAG) && shouldClearFallFlag(player)) {
            player.entityData.setBoolean(VOID_FALL_FLAG, false)
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    fun onPlayerFall(event: LivingFallEvent) {
        val player = event.entity as? EntityPlayerMP ?: return
        if (!player.entityData.getBoolean(VOID_FALL_FLAG)) return

        player.entityData.setBoolean(VOID_FALL_FLAG, false)
        if (!event.isCanceled && event.distance > 0f) {
            val damage = landingDamage(player.health)
            if (damage > 0f) {
                player.attackEntityFrom(DamageSource.fall, damage)
            }
        }
        event.distance = 0f
        event.isCanceled = true
    }

    private fun rescueFromVoid(
        player: EntityPlayerMP,
        connection: NetHandlerPlayServer,
    ) {
        player.addPotionEffect(
            PotionEffect(Potion.blindness.id, BLINDNESS_TICKS, BLINDNESS_AMPLIFIER)
        )
        player.riddenByEntity?.mountEntity(null)
        player.mountEntity(null)
        connection.setPlayerLocation(
            player.posX,
            fallingHeight.toDouble(),
            player.posZ,
            player.rotationYaw,
            player.rotationPitch,
        )
        player.entityData.setBoolean(VOID_FALL_FLAG, true)
    }

    private fun shouldClearFallFlag(player: EntityPlayerMP): Boolean {
        val safeBlock =
            player.isInWater ||
                player.isOnLadder ||
                player.worldObj.isMaterialInBB(player.boundingBox, Material.web)
        return safeBlock || player.capabilities.isFlying || player.capabilities.allowFlying
    }
}
