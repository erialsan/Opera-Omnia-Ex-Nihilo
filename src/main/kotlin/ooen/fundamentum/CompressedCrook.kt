package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import kotlin.math.sqrt
import net.minecraft.entity.Entity
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapedOreRecipe

private const val COMPRESSION_FACTOR = 4
private const val PUSH_SPEED = 2.0

internal object CompressedCrook :
    Crook(
        durability = WOODEN_CROOK_DURABILITY * COMPRESSION_FACTOR,
        leafDigSpeed = CROOK_LEAF_DIG_SPEED * COMPRESSION_FACTOR,
    ) {
    private const val ID = "compressed_crook"

    init {
        setUnlocalizedName("ooen.$ID")
        setTextureName("ooen_fundamentum:$ID")
        setCreativeTab(Fundamentum.creativeTab)
        setFull3D()
    }

    fun register(woodenCrook: Item) {
        GameRegistry.registerItem(this, ID)
        GameRegistry.addRecipe(
            ShapedOreRecipe(
                ItemStack(this),
                "CC",
                " C",
                " C",
                'C',
                ItemStack(woodenCrook, 1, OreDictionary.WILDCARD_VALUE),
            )
        )
    }

    override fun onLeftClickEntity(
        stack: ItemStack,
        player: EntityPlayer,
        entity: Entity,
    ): Boolean = push(stack, player, entity)

    override fun itemInteractionForEntity(
        stack: ItemStack,
        player: EntityPlayer,
        target: EntityLivingBase,
    ): Boolean = push(stack, player, target)

    private fun push(
        stack: ItemStack,
        player: EntityPlayer,
        target: Entity,
    ): Boolean {
        val dx = target.posX - player.posX
        val dz = target.posZ - player.posZ
        val distance = sqrt(dx * dx + dz * dz)
        if (distance == 0.0) return true

        if (!player.worldObj.isRemote) {
            val lift = if (target.posY > player.posY) 0.5 else 0.0
            target.addVelocity(dx / distance * PUSH_SPEED, lift, dz / distance * PUSH_SPEED)
            target.velocityChanged = true
            stack.damageItem(1, player)
        }
        return true
    }
}
