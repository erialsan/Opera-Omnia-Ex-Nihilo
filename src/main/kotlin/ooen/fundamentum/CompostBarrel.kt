package ooen.fundamentum

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.creativetab.CreativeTabs
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.IIcon
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import ooen.collectBlockOutput
import ooen.exchangeBucket
import ooen.isEmptyBucket

internal const val COMPOST_CAPACITY = 8
internal const val COMPOST_TICKS = 200
private const val WOOD_BARREL_HARDNESS = 1.5f

internal enum class BarrelMaterial(val blockMaterial: Material) {
    WOOD(Material.wood),
    STONE(Material.rock),
    GLASS(Material.glass),
}

internal class CompostBarrel(
    private val wood: VanillaWood?,
    id: String = "barrel${wood?.suffix ?: "_stone"}",
    private val surface: Pair<Block, Int>? = null,
    private val kind: BarrelMaterial =
        if (wood == null) BarrelMaterial.STONE else BarrelMaterial.WOOD,
) : Block(kind.blockMaterial) {
    val acceptsHotFluids: Boolean
        get() = kind != BarrelMaterial.WOOD

    private val stained: Boolean
        get() = surface?.first == Blocks.stained_glass

    init {
        setBlockName("ooen.$id")
        when (kind) {
            BarrelMaterial.WOOD -> setHardness(WOOD_BARREL_HARDNESS).setStepSound(soundTypeWood)
            BarrelMaterial.STONE -> {
                setHardness(2f).setStepSound(soundTypeStone)
                setHarvestLevel("pickaxe", 0)
            }
            BarrelMaterial.GLASS -> setHardness(0.7f).setStepSound(soundTypeGlass)
        }
    }

    override fun isOpaqueCube(): Boolean = false

    override fun renderAsNormalBlock(): Boolean = false

    override fun getRenderType(): Int = Fundamentum.barrelRenderType

    @SideOnly(Side.CLIENT)
    override fun getRenderBlockPass(): Int = if (kind == BarrelMaterial.GLASS) 1 else 0

    override fun hasTileEntity(metadata: Int): Boolean = true

    override fun createTileEntity(
        world: World,
        metadata: Int,
    ): TileEntity = BarrelContents()

    override fun onBlockActivated(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        player: EntityPlayer,
        side: Int,
        hitX: Float,
        hitY: Float,
        hitZ: Float,
    ): Boolean {
        val contents = world.getTileEntity(x, y, z) as? BarrelContents ?: return false
        val held = player.currentEquippedItem
        if (held == null) {
            val slot = if (player.isSneaking) BARREL_INPUT else BARREL_OUTPUT
            if (contents.getStackInSlot(slot) == null) return false
            if (!world.isRemote) {
                contents.decrStackSize(slot, contents.inventoryStackLimit)?.let {
                    player.collectBlockOutput(world, x, y, z, it)
                }
            }
            return true
        }
        if (held.stackSize <= 0) return false
        val direction = ForgeDirection.getOrientation(side)
        val filled = FluidContainerRegistry.getFluidForFilledItem(held)
        val empty = FluidContainerRegistry.drainFluidContainer(held)
        if (filled?.amount == BUCKET_VOLUME && empty != null && empty.isEmptyBucket()) {
            if (contents.fill(direction, filled, false) == filled.amount && !world.isRemote) {
                contents.fill(direction, filled, true)
                if (!player.capabilities.isCreativeMode) player.exchangeBucket(held, empty)
            }
            return true
        }
        if (held.isEmptyBucket()) {
            val fluid = contents.drain(direction, BUCKET_VOLUME, false) ?: return true
            if (fluid.amount != BUCKET_VOLUME) return true
            val bucket = FluidContainerRegistry.fillFluidContainer(fluid, held) ?: return true
            if (!world.isRemote) {
                contents.drain(direction, fluid, true)
                player.exchangeBucket(held, bucket)
            }
            return true
        }
        if (!contents.accepts(held)) return false
        if (!world.isRemote && contents.process(held) && !player.capabilities.isCreativeMode) {
            held.stackSize--
        }
        return true
    }

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) =
        BarrelRenderer.registerIcons(register)

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        side: Int,
        metadata: Int,
    ): IIcon =
        surface?.let { (block, variant) -> block.getIcon(side, if (stained) metadata else variant) }
            ?: wood?.let { Blocks.planks.getIcon(side, it.metadata) }
            ?: Blocks.stone.getIcon(side, 0)

    @SideOnly(Side.CLIENT)
    override fun getSubBlocks(item: Item, tab: CreativeTabs, stacks: MutableList<ItemStack>) {
        if (stained) Blocks.stained_glass.getSubBlocks(item, tab, stacks)
        else super.getSubBlocks(item, tab, stacks)
    }

    override fun damageDropped(metadata: Int): Int = if (stained) metadata else 0

    override fun breakBlock(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        block: Block,
        metadata: Int,
    ) {
        if (!world.isRemote) {
            val contents = world.getTileEntity(x, y, z) as? BarrelContents
            if (contents != null) {
                for (slot in 0 until contents.sizeInventory) {
                    contents.getStackInSlot(slot)?.let { dropBlockAsItem(world, x, y, z, it) }
                }
            }
        }
        super.breakBlock(world, x, y, z, block, metadata)
    }
}
