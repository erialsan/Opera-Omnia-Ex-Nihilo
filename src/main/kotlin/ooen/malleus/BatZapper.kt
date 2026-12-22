package ooen.malleus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.entity.passive.EntityBat
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.DamageSource
import net.minecraft.world.World
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.fundamentum.Fundamentum

private const val ZAP_RADIUS = 5.0
private const val ZAP_DAMAGE = 20f

internal object BatZapper : Item() {
    init {
        setUnlocalizedName("ooen.bat_zapper")
        setTextureName("ooen_malleus:bat_zapper")
        setCreativeTab(Fundamentum.creativeTab)
        setMaxStackSize(1)
        setMaxDamage(ToolMaterial.STONE.maxUses)
        setFull3D()
    }

    fun register() {
        GameRegistry.registerItem(this, "bat_zapper")
        GameRegistry.addRecipe(
            ShapedOreRecipe(
                ItemStack(this),
                " RG",
                " SR",
                "S  ",
                'S',
                "stickWood",
                'R',
                "dustRedstone",
                'G',
                "dustGlowstone",
            )
        )
    }

    override fun onItemRightClick(
        stack: ItemStack,
        world: World,
        player: EntityPlayer,
    ): ItemStack {
        zap(stack, player, player.posX, player.posY, player.posZ)
        return stack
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
        zap(stack, player, x + 0.5, y + 0.5, z + 0.5)
        return true
    }

    private fun zap(
        stack: ItemStack,
        player: EntityPlayer,
        x: Double,
        y: Double,
        z: Double,
    ) {
        val world = player.worldObj
        if (world.isRemote || !MalleusConfig.enableBatZapper) return
        val area =
            AxisAlignedBB.getBoundingBox(
                x - ZAP_RADIUS,
                y - ZAP_RADIUS,
                z - ZAP_RADIUS,
                x + ZAP_RADIUS,
                y + ZAP_RADIUS,
                z + ZAP_RADIUS,
            )
        val damage = DamageSource.causePlayerDamage(player)
        for (bat in
            world
                .getEntitiesWithinAABB(EntityBat::class.java, area)
                .filterIsInstance<EntityBat>()) {
            bat.attackEntityFrom(damage, ZAP_DAMAGE)
        }
        world.playSoundEffect(x, y, z, "fire.ignite", 1f, 1f)
        stack.damageItem(1, player)
    }
}
