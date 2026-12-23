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
import net.minecraftforge.event.entity.living.LivingFallEvent

private const val VOID_FALL_FLAG = "ooen_genesis:forgiving_void_fall"
private const val BLINDNESS_TICKS = 60
private const val BLINDNESS_AMPLIFIER = 3

internal class ForgivingVoid(
    private val settings: () -> GenesisConfig.ForgivingVoidSettings = {
        GenesisConfig.forgivingVoid
    }
) {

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
