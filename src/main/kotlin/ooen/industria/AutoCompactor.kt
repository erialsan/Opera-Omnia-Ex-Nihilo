package ooen.industria

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.util.Random
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.inventory.Container
import net.minecraft.inventory.InventoryCrafting
import net.minecraft.item.ItemStack
import net.minecraft.item.crafting.CraftingManager
import net.minecraft.util.IIcon
import net.minecraftforge.common.util.ForgeDirection

internal const val COMPACTOR_ID = "auto_compactor"
private const val COMPACTOR_CAPACITY = 32_000
private const val COMPACTOR_ENERGY_PER_TICK = 5
private const val COMPACTOR_TICKS = 10

internal class AutoCompactorBlock : AutoMachineBlock(COMPACTOR_ID, ::AutoCompactorTile) {
    private lateinit var topIcon: IIcon

    init {
        setBlockTextureName("ooen_industria:auto_compressor_side")
    }

    override fun isOpaqueCube(): Boolean = true

    override fun renderAsNormalBlock(): Boolean = true

    override fun getRenderType(): Int = 0

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) {
        super.registerBlockIcons(register)
        topIcon = register.registerIcon("ooen_industria:auto_compressor_top")
    }

    @SideOnly(Side.CLIENT)
    override fun getIcon(side: Int, metadata: Int): IIcon =
        if (side == ForgeDirection.UP.ordinal) topIcon else super.getIcon(side, metadata)
}

internal class AutoCompactorTile :
    AutoMachineTile<AutoCompactorTile.Recipe>(
        COMPACTOR_ID,
        usesTool = false,
        energyCapacity = COMPACTOR_CAPACITY,
    ) {
    class Recipe(val count: Int, val output: ItemStack)

    private class Lookup(val input: ItemStack, val recipe: Recipe?)

    private var lookup: Lookup? = null

    override val baseEnergyPerTick: Int = COMPACTOR_ENERGY_PER_TICK

    override fun workPerTick(tool: ItemStack?): Int = WORK_PER_BATCH / COMPACTOR_TICKS

    override fun canWork(): Boolean =
        !worldObj.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord)

    override fun acceptsInput(stack: ItemStack): Boolean = findRecipe(stack, null) != null

    override fun inputCount(recipe: Recipe): Int = recipe.count

    override fun roll(recipe: Recipe, random: Random, tool: ItemStack?): List<ItemStack> =
        listOf(recipe.output.copy())

    override fun findRecipe(input: ItemStack, tool: ItemStack?): Recipe? {
        if (input.hasTagCompound() || input.item.hasContainerItem(input)) return null
        val world = worldObj ?: return null
        val cached = lookup
        if (cached != null && cached.input.isItemEqual(input)) return cached.recipe

        val recipes = CraftingManager.getInstance().recipeList
        val sample = input.copy().apply { stackSize = 1 }
        for (side in 3 downTo 2) {
            val count = side * side
            if (input.maxStackSize < count) continue
            val grid = InventoryCrafting(RecipeContainer, side, side)
            for (slot in 0 until count) grid.setInventorySlotContents(slot, sample.copy())
            for (recipe in recipes) {
                if (
                    recipe.recipeSize != count ||
                        recipe.recipeOutput == null ||
                        !recipe.matches(grid, world)
                )
                    continue
                val output = recipe.getCraftingResult(grid)?.takeIf { it.stackSize > 0 } ?: continue
                return Recipe(count, output.copy()).also { lookup = Lookup(sample, it) }
            }
        }
        lookup = Lookup(sample, null)
        return null
    }
}

private object RecipeContainer : Container() {
    override fun canInteractWith(player: EntityPlayer): Boolean = false
}
