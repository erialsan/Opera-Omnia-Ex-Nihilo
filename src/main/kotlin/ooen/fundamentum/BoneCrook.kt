package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraftforge.oredict.ShapedOreRecipe

private const val BONE_CROOK_DURABILITY = 200
private const val BONE_CROOK_LEAF_SPEED = 8f

internal object BoneCrook :
    Crook(durability = BONE_CROOK_DURABILITY, leafDigSpeed = BONE_CROOK_LEAF_SPEED) {
    init {
        setUnlocalizedName("ooen.bone_crook")
        setTextureName("ooen_fundamentum:bone_crook")
        setCreativeTab(Fundamentum.creativeTab)
    }

    fun register() {
        GameRegistry.registerItem(this, "bone_crook")
        GameRegistry.addRecipe(ShapedOreRecipe(ItemStack(this), "BB", " B", " B", 'B', Items.bone))
    }

    override fun getIsRepairable(tool: ItemStack, material: ItemStack): Boolean =
        material.item === Items.bone
}
