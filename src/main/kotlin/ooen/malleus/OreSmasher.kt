package ooen.malleus

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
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
    ): Boolean = Malleus.canCrushOre(block)

    override fun getDigSpeed(
        stack: ItemStack,
        block: Block,
        metadata: Int,
    ): Float =
        if (Malleus.canCrushOre(block, metadata)) ORE_SMASHER_DIG_SPEED
        else super.getDigSpeed(stack, block, metadata)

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

        // Run normal ItemBlock placement before spending materials so Forge can cancel safely.
        fun place(
            output: ItemStack,
            ingredients: Map<Int, Int>,
        ): Boolean {
            val block = output.copy().apply { stackSize = 1 }
            if (
                !block.tryPlaceItemIntoWorld(player, world, x, y, z, side, hitX, hitY, hitZ) ||
                    block.stackSize != 0
            ) {
                return false
            }
            if (!player.capabilities.isCreativeMode) {
                for ((slot, count) in ingredients) inventory.decrStackSize(slot, count)
                inventory.markDirty()
            }
            return true
        }

        for ((slot, item) in carried) {
            if (Malleus.canCrushOre(Block.getBlockFromItem(item.item), item.itemDamage)) {
                return place(item, mapOf(slot to 1))
            }
        }

        for (metal in MetalCatalog.names()) {
            for ((fragments, form) in PLACEABLE_FORMS) {
                val samples = OreDictionary.getOres(fragments.oreKey(metal), false)
                var remaining = FRAGMENTS_PER_ORE_BLOCK
                val ingredients = mutableMapOf<Int, Int>()
                for ((slot, item) in carried) {
                    if (samples.none { OreDictionary.itemMatches(it, item, false) }) continue
                    val count = minOf(item.stackSize, remaining)
                    ingredients[slot] = count
                    remaining -= count
                    if (remaining == 0) break
                }
                if (remaining != 0) continue
                val output = MetalCatalog.candidates(metal, form).firstOrNull() ?: continue
                return place(output, ingredients)
            }
        }
        return false
    }
}

private val PLACEABLE_FORMS =
    listOf(MetalForm.SMALL_GRAVEL to MetalForm.GRAVEL, MetalForm.SMALL_SAND to MetalForm.SAND)
