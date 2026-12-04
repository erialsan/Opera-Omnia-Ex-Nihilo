package ooen.nexus

import WayofTime.alchemicalWizardry.api.altarRecipeRegistry.AltarRecipeRegistry
import WayofTime.alchemicalWizardry.api.bindingRegistry.BindingRegistry
import WayofTime.alchemicalWizardry.api.items.interfaces.IBindable
import WayofTime.alchemicalWizardry.api.soulNetwork.SoulNetworkHandler
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import ooen.fundamentum.Fundamentum
import ooen.malleus.CrushingRecipes
import ooen.malleus.PoweredHammer

private const val NETHER_STAR_ALTAR_TIER = 4
private const val NETHER_STAR_LP_COST = 20_000
private const val NETHER_STAR_LP_CONSUMPTION_RATE = 20
private const val NETHER_STAR_LP_DRAIN_RATE = 20
private const val BOUND_HAMMER_DIG_SPEED = 12f
private const val BOUND_HAMMER_LP_PER_HARVEST = 5

internal fun registerBloodMagicFeatures() {
    val diamondHammer = requireNotNull(GameRegistry.findItem("ooen_malleus", "diamond_hammer"))
    val hammer = BoundHammer()
    GameRegistry.registerItem(hammer, "bound_hammer")
    BindingRegistry.registerRecipe(ItemStack(hammer), ItemStack(diamondHammer))

    val star =
        Item()
            .setUnlocalizedName("ooen.uncharged_nether_star")
            .setTextureName("nether_star")
            .setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerItem(star, "uncharged_nether_star")
    GameRegistry.addShapedRecipe(
        ItemStack(star),
        "SSS",
        "NQN",
        "DPD",
        'S',
        ItemStack(Items.skull, 1, 1),
        'N',
        Blocks.soul_sand,
        'Q',
        Items.quartz,
        'D',
        Items.diamond,
        'P',
        Items.diamond_pickaxe,
    )
    AltarRecipeRegistry.registerAltarRecipe(
        ItemStack(Items.nether_star),
        ItemStack(star),
        NETHER_STAR_ALTAR_TIER,
        NETHER_STAR_LP_COST,
        NETHER_STAR_LP_CONSUMPTION_RATE,
        NETHER_STAR_LP_DRAIN_RATE,
        false,
    )
}

private class BoundHammer : Item(), IBindable, PoweredHammer {
    override val usableInMachines = false

    init {
        setUnlocalizedName("ooen.bound_hammer")
        setTextureName("ooen_malleus:diamond_hammer")
        setCreativeTab(Fundamentum.creativeTab)
        setMaxStackSize(1)
        setFull3D()
    }

    private fun isActivated(stack: ItemStack): Boolean =
        stack.tagCompound?.getBoolean("isActive") == true

    override fun onItemRightClick(
        stack: ItemStack,
        world: World,
        player: EntityPlayer,
    ): ItemStack {
        if (world.isRemote) return stack
        SoulNetworkHandler.checkAndSetItemOwner(stack, player)
        val tag = stack.tagCompound ?: return stack
        if (tag.getString("ownerName") == player.commandSenderName) {
            tag.setBoolean("isActive", !isActivated(stack))
        }
        return stack
    }

    override fun canHarvestBlock(
        block: Block,
        stack: ItemStack,
    ): Boolean = isActivated(stack) && CrushingRecipes.canCrush(block, compressed = false)

    override fun getDigSpeed(
        stack: ItemStack,
        block: Block,
        metadata: Int,
    ): Float =
        if (isActivated(stack) && CrushingRecipes.canCrush(block, false, metadata)) {
            BOUND_HAMMER_DIG_SPEED
        } else {
            1f
        }

    override fun consumeHarvestEnergy(stack: ItemStack): Boolean =
        isActivated(stack) &&
            SoulNetworkHandler.syphonFromNetwork(stack, BOUND_HAMMER_LP_PER_HARVEST) ==
                BOUND_HAMMER_LP_PER_HARVEST
}
