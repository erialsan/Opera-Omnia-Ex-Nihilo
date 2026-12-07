package ooen

import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.inventory.Container
import net.minecraft.inventory.InventoryCrafting
import net.minecraft.item.ItemStack
import net.minecraft.item.crafting.CraftingManager
import net.minecraft.item.crafting.FurnaceRecipes
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.core.*
import ooen.fundamentum.Ash
import ooen.fundamentum.BarrelContents
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.Crook
import ooen.fundamentum.Crooks
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.PlantInputs
import ooen.fundamentum.VanillaWood
import ooen.tool.*
import ooen.vessel.*

internal fun checkOmniaFeatures() {
    checkBarrelSeepage()
    checkAsh()
    checkBoneCrook()
}

private fun checkBarrelSeepage() {
    val wooden = CompostBarrel(VanillaWood.OAK)
    GameRegistry.registerBlock(wooden, "regression_seeping_barrel")
    val glass = checkNotNull(GameRegistry.findBlock("ooen_transmutatio", "glass_barrel"))
    val water = FluidRegistry.WATER
    val witchWater = checkNotNull(FluidRegistry.getFluid(WITCH_WATER_NAME))

    fun seepage(
        barrel: Block,
        fluid: Fluid,
        amount: Int,
        target: Block,
        metadata: Int = 0,
    ): Pair<Block, Int> {
        val world = FeatureTestWorld()
        check(world.setBlock(0, 64, 0, barrel))
        check(world.setBlock(1, 63, 1, target, metadata, 3))
        world.setBlock(1, 64, 0, Blocks.cobblestone)
        val tile = world.getTileEntity(0, 64, 0) as BarrelContents
        check(tile.fill(ForgeDirection.UP, FluidStack(fluid, amount), true) == amount)
        // The first roll falls between the dry quarter-full and half-full probabilities.
        world.rand.setSeed(5184)
        tile.updateEntity()
        check(tile.liquid?.amount == amount)
        check(world.getBlock(1, 64, 0) === Blocks.cobblestone)
        return world.getBlock(1, 63, 1) to world.getBlockMetadata(1, 63, 1)
    }

    check(seepage(wooden, water, 500, Blocks.cobblestone) == (Blocks.mossy_cobblestone to 0))
    check(seepage(wooden, water, 250, Blocks.cobblestone) == (Blocks.cobblestone to 0))
    check(seepage(wooden, water, 1000, Blocks.stonebrick) == (Blocks.stonebrick to 1))
    check(seepage(wooden, water, 1000, Blocks.stonebrick, 3) == (Blocks.stonebrick to 3))
    check(seepage(wooden, witchWater, 1000, Blocks.grass) == (Blocks.mycelium to 0))
    check(seepage(glass, water, 1000, Blocks.cobblestone) == (Blocks.cobblestone to 0))
}

private fun checkAsh() {
    Ash.register()
    check(FurnaceRecipes.smelting().getSmeltingResult(ItemStack(Items.stick))?.item === Ash)
    val world = FeatureTestWorld()
    val player = processingTestPlayer(world)
    check(world.setBlock(0, 63, 0, Blocks.farmland))
    check(world.setBlock(0, 64, 0, Blocks.wheat))
    val ash = ItemStack(Ash)
    check(Ash.onItemUse(ash, player, world, 0, 64, 0, ForgeDirection.UP.ordinal, 0.5f, 0.5f, 0.5f))
    check(ash.stackSize == 0 && world.getBlockMetadata(0, 64, 0) > 0)
    val compost = ItemStack(Ash)
    check(PlantInputs.acceptsCompost(compost) && !PlantInputs.accepts(compost))
}

private fun checkBoneCrook() {
    Crooks.registerBase()
    val boneCrook = checkNotNull(GameRegistry.findItem("ooen_fundamentum", "bone_crook") as? Crook)
    val world = FeatureTestWorld()
    val grid =
        InventoryCrafting(
            object : Container() {
                override fun canInteractWith(player: EntityPlayer): Boolean = false
            },
            3,
            3,
        )
    for (slot in listOf(0, 1, 4, 7)) grid.setInventorySlotContents(slot, ItemStack(Items.bone))
    val crook = checkNotNull(CraftingManager.getInstance().findMatchingRecipe(grid, world))
    check(crook.item === boneCrook && crook.maxDamage == 200)
    check(boneCrook.getDigSpeed(crook, Blocks.leaves, 0) == 8f)
    check(boneCrook.getDigSpeed(crook, Blocks.stone, 0) == 1f)
    check(boneCrook.getIsRepairable(crook, ItemStack(Items.bone)))
    val player = processingTestPlayer(world)
    player.inventory.setInventorySlotContents(0, crook)
    check(Fundamentum.useCrook(player) && crook.itemDamage == 1)
}
