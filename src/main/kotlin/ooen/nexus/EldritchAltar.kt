package ooen.nexus

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import ooen.fundamentum.Fundamentum
import thaumcraft.api.aspects.Aspect
import thaumcraft.api.aspects.AspectList
import thaumcraft.api.nodes.INode
import thaumcraft.api.nodes.NodeType

private const val DARK_NODE_ENTROPY = 30

internal fun registerEldritchAltar(resources: Item) {
    val altar = GameRegistry.findBlock("Thaumcraft", "blockEldritch") ?: return
    val airy = GameRegistry.findBlock("Thaumcraft", "blockAiry") ?: return
    val obsidian = GameRegistry.findBlock("Thaumcraft", "blockCosmeticSolid") ?: return
    val kit = EldritchAltarKit(altar, airy)
    GameRegistry.registerItem(kit, "eldritch_altar_kit")
    GameRegistry.addShapedRecipe(
        ItemStack(kit),
        " V ",
        "SES",
        "OOO",
        'V',
        ItemStack(resources, 1, 16),
        'S',
        ItemStack(resources, 1, SALIS_MUNDUS_META),
        'E',
        Items.ender_eye,
        'O',
        ItemStack(obsidian, 1, 0),
    )
}

private class EldritchAltarKit(
    private val altar: Block,
    private val airy: Block,
) : Item() {
    init {
        setUnlocalizedName("ooen.eldritch_altar_kit")
        setTextureName("ender_eye")
        setCreativeTab(Fundamentum.creativeTab)
        setMaxStackSize(1)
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
        if (
            stack.stackSize <= 0 ||
                side != ForgeDirection.UP.ordinal ||
                y !in 0 until world.height - 2
        ) {
            return false
        }
        if (
            (y + 1..y + 2).any {
                world.getBlock(x, it, z) != Blocks.air ||
                    !world.canMineBlock(player, x, it, z) ||
                    !player.canPlayerEdit(x, it, z, side, stack)
            }
        ) {
            return false
        }
        if (world.isRemote) return true

        val altarY = y + 1
        val nodeY = y + 2
        if (!world.setBlock(x, altarY, z, altar, 0, 3)) return false
        if (!world.setBlock(x, nodeY, z, airy, 0, 3)) {
            world.setBlockToAir(x, altarY, z)
            return false
        }
        val tile = world.getTileEntity(x, nodeY, z)
        if (tile !is INode) {
            world.setBlockToAir(x, nodeY, z)
            world.setBlockToAir(x, altarY, z)
            return false
        }
        tile.setNodeType(NodeType.DARK)
        tile.setAspects(AspectList().add(Aspect.ENTROPY, DARK_NODE_ENTROPY))
        tile.setNodeVisBase(Aspect.ENTROPY, DARK_NODE_ENTROPY.toShort())
        tile.markDirty()
        world.markBlockForUpdate(x, nodeY, z)
        if (!player.capabilities.isCreativeMode) stack.stackSize--
        return true
    }
}
