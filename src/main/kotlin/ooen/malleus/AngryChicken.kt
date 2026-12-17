package ooen.malleus

import cpw.mods.fml.client.registry.RenderingRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.client.model.ModelChicken
import net.minecraft.client.renderer.entity.RenderLiving
import net.minecraft.entity.Entity
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.SharedMonsterAttributes
import net.minecraft.entity.ai.EntityAIAttackOnCollide
import net.minecraft.entity.ai.EntityAIHurtByTarget
import net.minecraft.entity.ai.EntityAILeapAtTarget
import net.minecraft.entity.ai.EntityAILookIdle
import net.minecraft.entity.ai.EntityAINearestAttackableTarget
import net.minecraft.entity.ai.EntityAISwimming
import net.minecraft.entity.ai.EntityAIWander
import net.minecraft.entity.ai.EntityAIWatchClosest
import net.minecraft.entity.monster.EntityMob
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.util.MathHelper
import net.minecraft.util.ResourceLocation
import net.minecraft.world.World

private const val WIDTH = 0.4f
private const val LEAP_SPEED = 0.4f
private const val WANDER_PRIORITY = 7
private const val MAX_HEALTH = 25.0
private const val MOVEMENT_SPEED = 0.45
private const val ATTACK_DAMAGE = 4.0
private const val STEP_VOLUME = 0.15f
private const val SHADOW_SIZE = 0.3f

class AngryChicken(world: World) : EntityMob(world) {
    init {
        setSize(WIDTH, 1f)
        health = maxHealth
        tasks.addTask(0, EntityAISwimming(this))
        tasks.addTask(1, EntityAILeapAtTarget(this, LEAP_SPEED))
        tasks.addTask(2, EntityAIAttackOnCollide(this, 1.0, true))
        tasks.addTask(WANDER_PRIORITY, EntityAIWander(this, 1.0))
        tasks.addTask(8, EntityAIWatchClosest(this, EntityPlayer::class.java, 8f))
        tasks.addTask(8, EntityAILookIdle(this))
        targetTasks.addTask(1, EntityAIHurtByTarget(this, false))
        targetTasks.addTask(
            2,
            EntityAINearestAttackableTarget(this, EntityPlayer::class.java, 0, true),
        )
    }

    override fun isAIEnabled(): Boolean = true

    override fun applyEntityAttributes() {
        super.applyEntityAttributes()
        getEntityAttribute(SharedMonsterAttributes.maxHealth).baseValue = MAX_HEALTH
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).baseValue = MOVEMENT_SPEED
        getEntityAttribute(SharedMonsterAttributes.attackDamage).baseValue = ATTACK_DAMAGE
    }

    override fun getLivingSound(): String = "mob.chicken.say"

    override fun getHurtSound(): String = "mob.chicken.hurt"

    override fun getDeathSound(): String = "mob.chicken.hurt"

    override fun func_145780_a(
        x: Int,
        y: Int,
        z: Int,
        block: Block,
    ) {
        playSound("mob.chicken.step", STEP_VOLUME, 1f)
    }

    override fun dropFewItems(
        recentlyHit: Boolean,
        looting: Int,
    ) {
        repeat(rand.nextInt(3) + rand.nextInt(1 + looting)) { dropItem(Items.feather, 1) }
        dropItem(if (isBurning) Items.cooked_chicken else Items.chicken, 1)
        entityDropItem(ChickenStick.angryDrop(), 0f)
    }
}

@SideOnly(Side.CLIENT)
internal object AngryChickenRenderer : RenderLiving(ModelChicken(), SHADOW_SIZE) {
    private val texture = ResourceLocation("ooen_malleus", "textures/entity/angry_chicken.png")

    fun register() =
        RenderingRegistry.registerEntityRenderingHandler(AngryChicken::class.java, this)

    override fun getEntityTexture(entity: Entity): ResourceLocation = texture

    override fun handleRotationFloat(
        entity: EntityLivingBase,
        partialTick: Float,
    ): Float =
        if (entity.onGround) {
            0f
        } else {
            (MathHelper.sin((entity.ticksExisted + partialTick) * 2f) + 1f) / 2f
        }
}
