package ooen.transmutatio

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.creativetab.CreativeTabs
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemBlock
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraft.world.World
import net.minecraftforge.oredict.OreDictionary
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.fundamentum.Fundamentum

private const val FINAL_TIER = 3
private const val CURING_TICKS = 2100
private const val HARD_STONE_HARDNESS = 50f
private const val HARD_STONE_RESISTANCE = 6000f

internal fun registerHardStone() {
    val stone = HardStone().setCreativeTab(Fundamentum.creativeTab)
    GameRegistry.registerBlock(stone, HardStoneItem::class.java, "hard_stone")
    GameRegistry.registerTileEntity(HardStoneCuring::class.java, "ooen_transmutatio:hard_stone")
    val obsidian = Item.getItemFromBlock(Blocks.obsidian)
    if (OreDictionary.getOres("obsidian", false).none { it.item == obsidian }) {
        OreDictionary.registerOre("obsidian", Blocks.obsidian)
    }
    for (tier in 0..FINAL_TIER) {
        val input = if (tier == 0) "obsidian" else ItemStack(stone, 1, tier - 1)
        GameRegistry.addRecipe(
            ShapedOreRecipe(ItemStack(stone, 1, tier), "SSS", "SSS", "SSS", 'S', input)
        )
    }
}

internal class HardStone : Block(Material.rock) {
    init {
        setBlockName("ooen.hard_stone")
        setBlockTextureName("obsidian")
        setHardness(HARD_STONE_HARDNESS)
        setResistance(HARD_STONE_RESISTANCE)
        setStepSound(soundTypeStone)
        setHarvestLevel("pickaxe", 3)
    }

    override fun damageDropped(metadata: Int): Int = metadata.coerceIn(0, FINAL_TIER)

    override fun hasTileEntity(metadata: Int): Boolean = metadata == FINAL_TIER

    override fun createTileEntity(
        world: World,
        metadata: Int,
    ): TileEntity? = if (hasTileEntity(metadata)) HardStoneCuring() else null

    @SideOnly(Side.CLIENT)
    override fun getSubBlocks(
        item: Item,
        tab: CreativeTabs?,
        stacks: MutableList<ItemStack>,
    ) {
        for (tier in 0..FINAL_TIER) stacks.add(ItemStack(item, 1, tier))
    }
}

internal class HardStoneItem(block: Block) : ItemBlock(block) {
    init {
        setHasSubtypes(true)
    }

    override fun getMetadata(damage: Int): Int = damage.coerceIn(0, FINAL_TIER)

    override fun getUnlocalizedName(stack: ItemStack): String =
        "${super.getUnlocalizedName(stack)}.${getMetadata(stack.itemDamage)}"
}

internal class HardStoneCuring : TileEntity() {
    private var ticks = 0

    override fun updateEntity() {
        if (worldObj.isRemote) return
        if (ticks < CURING_TICKS) {
            ticks++
            markDirty()
        }
        if (ticks == CURING_TICKS) worldObj.setBlock(xCoord, yCoord, zCoord, Blocks.bedrock)
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setInteger("CuringTicks", ticks)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        ticks = tag.getInteger("CuringTicks").coerceIn(0, CURING_TICKS)
    }
}
