package ooen.malleus

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.entity.player.InventoryPlayer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.world.World
import net.minecraftforge.oredict.OreDictionary
import ooen.fundamentum.Fundamentum
import ooen.materia.FRAGMENTS_PER_ORE_BLOCK
import ooen.materia.MetalCatalog
import ooen.materia.MetalForm

private const val ORE_SMASHER_DIG_SPEED = 4f

internal class OreSmasher : Item() {
    init {
        setUnlocalizedName("ooen.ore_smasher")
        setTextureName("ooen_malleus:stone_hammer")
        setCreativeTab(Fundamentum.creativeTab)
        setMaxStackSize(1)
        setFull3D()
    }

    override fun canHarvestBlock(
        block: Block,
        stack: ItemStack,
    ): Boolean = CrushingRecipes.canCrushOre(block)

    override fun getDigSpeed(
        stack: ItemStack,
        block: Block,
        metadata: Int,
    ): Float =
        if (CrushingRecipes.canCrushOre(block, metadata)) {
            ORE_SMASHER_DIG_SPEED
        } else {
            super.getDigSpeed(stack, block, metadata)
        }

    @SideOnly(Side.CLIENT)
    override fun getColorFromItemStack(
        stack: ItemStack,
        pass: Int,
    ): Int = 0xFFBF58

    override fun onItemUseFirst(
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
        if (world.isRemote) return false
        val inventory = player.inventory
        val carried =
            inventory.mainInventory.mapIndexedNotNull { slot, item ->
                item?.takeIf { it.stackSize > 0 }?.let { IndexedValue(slot, it) }
            }

        val ore = carried.firstOrNull {
            val stack = it.value
            CrushingRecipes.canCrushOre(Block.getBlockFromItem(stack.item), stack.itemDamage)
        }
        val placement =
            if (ore != null) {
                Placement(ore.value, mapOf(ore.index to 1))
            } else {
                craftableOre(carried)
            }
        return placement != null &&
            placeOre(placement, player, inventory) { block ->
                block.tryPlaceItemIntoWorld(player, world, x, y, z, side, hitX, hitY, hitZ)
            }
    }

    // Run normal ItemBlock placement before spending materials so Forge can cancel safely.
    private fun placeOre(
        placement: Placement,
        player: EntityPlayer,
        inventory: InventoryPlayer,
        tryPlace: (ItemStack) -> Boolean,
    ): Boolean {
        val block = placement.output.copy().apply { stackSize = 1 }
        if (!tryPlace(block) || block.stackSize != 0) return false
        if (!player.capabilities.isCreativeMode) {
            for ((slot, count) in placement.ingredients) inventory.decrStackSize(slot, count)
            inventory.markDirty()
        }
        return true
    }

    private fun craftableOre(carried: List<IndexedValue<ItemStack>>): Placement? {
        for (metal in MetalCatalog.names()) {
            for ((fragments, form) in PLACEABLE_FORMS) {
                val samples = OreDictionary.getOres(fragments.oreKey(metal), false)
                val ingredients = gatherFragments(samples, carried) ?: continue
                val output = MetalCatalog.candidates(metal, form).firstOrNull()
                if (output != null) return Placement(output, ingredients)
            }
        }
        return null
    }

    private fun gatherFragments(
        samples: List<ItemStack>,
        carried: List<IndexedValue<ItemStack>>,
    ): Map<Int, Int>? {
        var remaining = FRAGMENTS_PER_ORE_BLOCK
        val ingredients = mutableMapOf<Int, Int>()
        for ((slot, item) in carried) {
            if (samples.any { OreDictionary.itemMatches(it, item, false) }) {
                val count = minOf(item.stackSize, remaining)
                ingredients[slot] = count
                remaining -= count
                if (remaining == 0) return ingredients
            }
        }
        return null
    }

    private class Placement(
        val output: ItemStack,
        val ingredients: Map<Int, Int>,
    )
}

private val PLACEABLE_FORMS =
    listOf(MetalForm.SMALL_GRAVEL to MetalForm.GRAVEL, MetalForm.SMALL_SAND to MetalForm.SAND)
