package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.entity.Entity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.fundamentum.Fundamentum
import ooen.malleus.Hammer
import vazkii.botania.api.mana.IManaUsingItem
import vazkii.botania.api.mana.ManaItemHandler

internal fun registerManaHammer() {
    val hammer = ManaHammer()
    GameRegistry.registerItem(hammer, "mana_hammer")
    GameRegistry.addRecipe(
        ShapedOreRecipe(
                ItemStack(hammer),
                " M ",
                " TM",
                "T  ",
                'M',
                "ingotManasteel",
                'T',
                "livingwoodTwig",
            )
            .setMirrored(false)
    )
}

private class ManaHammer : Hammer("mana_hammer", 300), IManaUsingItem {
    init {
        setTextureName("ooen_malleus:diamond_hammer")
        setCreativeTab(Fundamentum.creativeTab)
    }

    override fun usesMana(stack: ItemStack): Boolean = true

    override fun onUpdate(
        stack: ItemStack,
        world: World,
        entity: Entity,
        slot: Int,
        held: Boolean,
    ) {
        if (world.isRemote || entity !is EntityPlayer || stack.itemDamage == 0) return
        if (ManaItemHandler.requestManaExactForTool(stack, entity, 120, true)) {
            stack.itemDamage--
            entity.inventory.markDirty()
        }
    }
}
