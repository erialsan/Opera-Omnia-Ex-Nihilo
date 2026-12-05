package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemDye
import net.minecraft.item.ItemStack
import net.minecraft.world.World

private const val BONEMEAL_EFFECT = 2005

internal object Ash : Item() {
    init {
        setUnlocalizedName("ooen.ash")
        setTextureName("ooen_fundamentum:ash")
        setCreativeTab(Fundamentum.creativeTab)
    }

    fun register() {
        GameRegistry.registerItem(this, "ash")
        GameRegistry.addSmelting(Items.stick, ItemStack(this), 0f)
    }

    override fun onItemUse(
        stack: ItemStack,
        player: EntityPlayer,
        world: World,
        x: Int,
        y: Int,
        z: Int,
        side: Int,
        hitX: Float,
        hitY: Float,
        hitZ: Float,
    ): Boolean {
        if (!player.canPlayerEdit(x, y, z, side, stack)) return false
        val fertilizer = if (player.capabilities.isCreativeMode) stack.copy() else stack
        if (!ItemDye.applyBonemeal(fertilizer, world, x, y, z, player)) return false
        if (!world.isRemote) world.playAuxSFX(BONEMEAL_EFFECT, x, y, z, 0)
        return true
    }
}
