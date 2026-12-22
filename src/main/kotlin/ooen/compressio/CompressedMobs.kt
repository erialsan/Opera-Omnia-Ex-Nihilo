package ooen.compressio

import cpw.mods.fml.common.eventhandler.EventPriority
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.entity.EntityAgeable
import net.minecraft.entity.EntityList
import net.minecraft.entity.EntityLiving
import net.minecraft.entity.monster.EntityPigZombie
import net.minecraft.entity.monster.EntitySkeleton
import net.minecraft.entity.monster.EntityZombie
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.util.StatCollector
import net.minecraftforge.common.config.Configuration
import net.minecraftforge.common.util.FakePlayer
import net.minecraftforge.event.entity.EntityJoinWorldEvent
import net.minecraftforge.event.entity.living.LivingDeathEvent
import ooen.core.BundledJson

private const val STATE = "ooen_compressio:mob_compression"
private const val ORDINARY: Byte = 1
private const val COMPRESSED: Byte = 2
private const val DECOMPRESSED: Byte = 3
private const val MOB_CONFIG = "compressedMobs"
private const val DEFAULT_COMPRESSION_CHANCE = 0.01f
private const val MAX_RELEASED_MOBS = 9
private const val RELEASE_SPREAD = 0.03

internal fun defaultCompressedMobs(): Array<String> =
    BundledJson.readArray("/ooen/compressio/compressed_mobs.json")
        .map { it.asString }
        .toTypedArray()

internal class CompressedMobs(
    private val chanceProvider: () -> Float = { CompressioConfig.chance },
    private val countProvider: () -> Int = { CompressioConfig.size },
    private val allowedProvider: () -> Set<String> = { CompressioConfig.allowedMobs.toSet() },
) {
    constructor(
        config: Configuration
    ) : this(
        chanceProvider =
            config
                .getFloat(
                    "chance",
                    MOB_CONFIG,
                    DEFAULT_COMPRESSION_CHANCE,
                    0f,
                    1f,
                    "Chance per eligible mob. Set to 0 to disable new compressed mobs.",
                )
                .let { value -> { value } },
        countProvider =
            config
                .getInt(
                    "size",
                    MOB_CONFIG,
                    MAX_RELEASED_MOBS,
                    1,
                    MAX_RELEASED_MOBS,
                    "Number of mobs released on a player kill.",
                )
                .let { value -> { value } },
        allowedProvider =
            config
                .getStringList(
                    "allowedMobs",
                    MOB_CONFIG,
                    defaultCompressedMobs(),
                    "Entity IDs from the Minecraft 1.7.10 registry, including capitalization.",
                )
                .toSet()
                .let { value -> { value } },
    )

    private val chance: Float
        get() = chanceProvider()

    private val count: Int
        get() = countProvider()

    private val allowed: Set<String>
        get() = allowedProvider()

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun onJoin(event: EntityJoinWorldEvent) {
        if (event.world.isRemote || chance <= 0f) return
        val mob = event.entity as? EntityLiving ?: return
        if (EntityList.getEntityString(mob) !in allowed || mob.entityData.hasKey(STATE)) return

        if (mob.hasCustomNameTag() || event.world.rand.nextFloat() >= chance) {
            mob.entityData.setByte(STATE, ORDINARY)
            return
        }
        mob.customNameTag =
            StatCollector.translateToLocalFormatted(
                "ooen.compressio.compressed_mob",
                mob.commandSenderName,
            )
        mob.alwaysRenderNameTag = true
        mob.entityData.setByte(STATE, COMPRESSED)
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun onDeath(event: LivingDeathEvent) {
        val mob = event.entityLiving as? EntityLiving ?: return
        val killer = event.source.entity as? EntityPlayer ?: return
        val id = EntityList.getEntityString(mob) ?: return
        val compressed = !mob.worldObj.isRemote && mob.entityData.getByte(STATE) == COMPRESSED
        val playerKill = killer !is FakePlayer && !EnchantmentHelper.getSilkTouchModifier(killer)
        if (compressed && playerKill) releaseMobs(mob, id)
    }

    private fun releaseMobs(
        mob: EntityLiving,
        id: String,
    ) {
        val world = mob.worldObj
        mob.entityData.setByte(STATE, DECOMPRESSED)
        repeat(count) {
            val child = EntityList.createEntityByName(id, world) as? EntityLiving ?: return
            if (child is EntityAgeable && mob is EntityAgeable) {
                child.growingAge = mob.growingAge.coerceAtMost(0)
            }
            if (child is EntityZombie && mob is EntityZombie) child.setChild(mob.isChild)
            if (child is EntitySkeleton && mob is EntitySkeleton) {
                child.skeletonType = mob.skeletonType
                child.setCurrentItemOrArmor(
                    0,
                    ItemStack(if (child.skeletonType == 1) Items.stone_sword else Items.bow),
                )
            }
            if (child is EntityPigZombie) {
                child.setCurrentItemOrArmor(0, ItemStack(Items.golden_sword))
            }
            child.entityData.setByte(STATE, ORDINARY)
            child.setLocationAndAngles(
                mob.posX,
                mob.posY + 0.5,
                mob.posZ,
                world.rand.nextFloat() * 360f,
                0f,
            )
            child.motionX = world.rand.nextGaussian() * RELEASE_SPREAD
            child.motionZ = world.rand.nextGaussian() * RELEASE_SPREAD
            world.spawnEntityInWorld(child)
        }
    }
}
