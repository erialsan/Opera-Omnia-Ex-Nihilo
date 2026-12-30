package ooen.malleus

import cpw.mods.fml.common.eventhandler.EventPriority
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.passive.EntityChicken
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.world.EnumDifficulty
import net.minecraft.world.World
import net.minecraftforge.event.entity.player.AttackEntityEvent
import net.minecraftforge.event.world.BlockEvent
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.fundamentum.Fundamentum

private const val ANGRY_STICK = "IsAngry"
private const val CHICKEN_SOUND_CHANCE = 0.2f
private const val CHICKEN_SPAWN_CHANCE = 0.008f
private const val CHICKEN_STICK_DIG_SPEED = 4f
private val chickenSounds =
    listOf("mob.chicken.say", "mob.chicken.hurt", "mob.chicken.plop", "mob.chicken.step")

internal object ChickenStick : Item() {
    init {
        setUnlocalizedName("ooen.chicken_stick")
        setTextureName("ooen_malleus:chicken_stick")
        setCreativeTab(Fundamentum.creativeTab)
        setMaxStackSize(1)
        setFull3D()
    }

    private fun recipe(
        block: Block,
        metadata: Int,
    ): CrushingRecipe? {
        if (!MalleusConfig.enableChickenStick || metadata != 0) return null
        return when (block) {
            Blocks.cobblestone,
            Blocks.gravel,
            Blocks.sand -> CrushingRecipes.find(block, metadata, false)

            else -> null
        }
    }

    override fun canHarvestBlock(
        block: Block,
        stack: ItemStack,
    ): Boolean = recipe(block, 0) != null

    override fun getDigSpeed(
        stack: ItemStack,
        block: Block,
        metadata: Int,
    ): Float =
        if (recipe(block, metadata) != null) {
            CHICKEN_STICK_DIG_SPEED
        } else {
            super.getDigSpeed(stack, block, metadata)
        }

    override fun onItemRightClick(
        stack: ItemStack,
        world: World,
        player: EntityPlayer,
    ): ItemStack {
        cluck(player)
        return stack
    }

    override fun hitEntity(
        stack: ItemStack,
        target: EntityLivingBase,
        attacker: EntityLivingBase,
    ): Boolean {
        cluck(attacker)
        return true
    }

    @SideOnly(Side.CLIENT)
    override fun hasEffect(
        stack: ItemStack,
        pass: Int,
    ): Boolean = stack.tagCompound?.getBoolean(ANGRY_STICK) == true

    fun angryDrop(): ItemStack =
        ItemStack(this).apply {
            tagCompound = NBTTagCompound().apply { setBoolean(ANGRY_STICK, true) }
        }

    fun harvest(event: BlockEvent.HarvestDropsEvent) {
        if (!MalleusConfig.enableChickenStick || event.isSilkTouching) return
        val recipe = recipe(event.block, event.blockMetadata) ?: return
        val world = event.world
        event.drops.clear()
        event.drops.addAll(recipe.roll(world.rand, 0))
        event.dropChance = 1f
        event.harvester?.let {
            cluck(it)
            OoenAchievements.grant(it, OoenAchievement.HAMMER)
            OoenAchievements.grant(it, OoenAchievement.CHICKEN_STICK)
            val dust = Malleus.dustItem
            if (dust != null && event.drops.any { drop -> drop.item === dust }) {
                OoenAchievements.grant(it, OoenAchievement.DUST)
            }
        }
        if (world.rand.nextFloat() < CHICKEN_SPAWN_CHANCE) {
            val chicken = EntityChicken(world)
            chicken.setPosition(event.x + 0.5, event.y + 0.5, event.z + 0.5)
            world.spawnEntityInWorld(chicken)
        }
    }

    private fun cluck(entity: EntityLivingBase) {
        val world = entity.worldObj
        if (!world.isRemote && world.rand.nextFloat() < CHICKEN_SOUND_CHANCE) {
            entity.playSound(chickenSounds[world.rand.nextInt(chickenSounds.size)], 1f, 1f)
        }
    }
}

internal object ChickenStickEvents {
    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun angerChicken(event: AttackEntityEvent) {
        if (!MalleusConfig.enableChickenStick) return
        val chicken = event.target as? EntityChicken ?: return
        val player = event.entityPlayer
        val stick =
            player.currentEquippedItem?.takeIf { it.item == Items.stick && it.stackSize > 0 }
                ?: return
        val world = chicken.worldObj
        val adult = !chicken.isChild && !chicken.isDead
        val allowsHostiles = !world.isRemote && world.difficultySetting != EnumDifficulty.PEACEFUL
        if (adult && allowsHostiles && replaceChicken(chicken, player)) {
            event.isCanceled = true
            if (!player.capabilities.isCreativeMode) {
                stick.stackSize--
                if (stick.stackSize == 0) player.destroyCurrentEquippedItem()
                player.inventory.markDirty()
            }
        }
    }

    private fun replaceChicken(
        chicken: EntityChicken,
        player: EntityPlayer,
    ): Boolean {
        val world = chicken.worldObj
        val angry = AngryChicken(world)
        angry.setLocationAndAngles(
            chicken.posX,
            chicken.posY,
            chicken.posZ,
            chicken.rotationYaw,
            chicken.rotationPitch,
        )
        angry.attackTarget = player
        if (chicken.hasCustomNameTag()) angry.customNameTag = chicken.customNameTag
        if (!world.spawnEntityInWorld(angry)) return false
        chicken.setDead()
        angry.playSound("mob.chicken.hurt", 1f, 0.5f)
        return true
    }
}
