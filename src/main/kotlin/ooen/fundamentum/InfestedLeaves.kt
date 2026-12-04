package ooen.fundamentum

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.util.Random
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.network.NetworkManager
import net.minecraft.network.play.server.S35PacketUpdateTileEntity
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.IIcon
import net.minecraft.world.IBlockAccess
import net.minecraft.world.World
import net.minecraftforge.common.IShearable
import net.minecraftforge.oredict.OreDictionary

private const val MATURE = 1
private const val START = 2
private const val TICKS_PER_PERCENT = 7
private const val MATURE_TICKS = 100 * TICKS_PER_PERCENT
private const val LEAF_HARDNESS = 0.2f
private const val STRING_CHANCE_DIVISOR_WITHOUT_CROOK = 40_000f
private const val SPREAD_INTERVAL_PERCENT = 5
private const val LEGACY_PROGRESS_STEPS = 10

internal class InfestedLeaves : Block(Material.leaves), IShearable {
    init {
        setBlockName("ooen.infested_leaves")
        setBlockTextureName("minecraft:leaves_oak")
        setHardness(LEAF_HARDNESS)
        setStepSound(soundTypeGrass)
        setTickRandomly(true)
    }

    override fun hasTileEntity(metadata: Int): Boolean = true

    override fun createTileEntity(
        world: World,
        metadata: Int,
    ): TileEntity = InfestedLeafData()

    override fun isLeaves(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ): Boolean = true

    override fun isOpaqueCube(): Boolean = false

    override fun updateTick(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        random: Random,
    ) {
        if (progressPercent(world, x, y, z) > 15) spread(world, x, y, z)
    }

    fun spread(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ) {
        for (nz in z - 1..z + 1) {
            if (spreadInPlane(world, x, y, nz)) return
        }
    }

    private fun spreadInPlane(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): Boolean {
        for (ny in y - 1..y + 1) {
            for (nx in x - 1..x + 1) {
                if (
                    canInfest(world, nx, ny, z) &&
                        world.rand.nextFloat() <= 0.5f &&
                        infest(world, nx, ny, z)
                ) {
                    return true
                }
            }
        }
        return false
    }

    fun canInfest(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): Boolean {
        if (y !in 0 until world.height || !world.blockExists(x, y, z)) return false
        val block = world.getBlock(x, y, z)
        return when {
            block === this || block === Blocks.air -> {
                false
            }

            block.isLeaves(world, x, y, z) -> {
                true
            }

            else -> {
                Item.getItemFromBlock(block)?.let { item ->
                    val stack =
                        ItemStack(item, 1, block.damageDropped(world.getBlockMetadata(x, y, z)))
                    OreDictionary.getOres("treeLeaves", false).any {
                        OreDictionary.itemMatches(it, stack, false)
                    }
                } == true
            }
        }
    }

    fun infest(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): Boolean {
        if (!canInfest(world, x, y, z)) return false
        val source = world.getBlock(x, y, z)
        val metadata = world.getBlockMetadata(x, y, z)
        if (!world.setBlock(x, y, z, this, START, 3)) return false
        data(world, x, y, z)?.setSource(source, metadata)
        return true
    }

    fun progressPercent(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ): Int =
        data(world, x, y, z)?.progress
            ?: elapsedFor(world.getBlockMetadata(x, y, z)) / TICKS_PER_PERCENT

    override fun onBlockHarvested(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        meta: Int,
        player: EntityPlayer,
    ) {
        if (world.isRemote || player.capabilities.isCreativeMode) return
        val progress = progressPercent(world, x, y, z)
        val count =
            if (Fundamentum.useCrook(player)) {
                if (world.rand.nextFloat() < progress / 100f) world.rand.nextInt(3) else 0
            } else {
                if (world.rand.nextFloat() < progress / STRING_CHANCE_DIVISOR_WITHOUT_CROOK) 1
                else 0
            }
        if (count > 0) dropBlockAsItem(world, x, y, z, ItemStack(Items.string, count))
    }

    override fun canSilkHarvest(): Boolean = false

    override fun getDrops(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        metadata: Int,
        fortune: Int,
    ): ArrayList<ItemStack> = arrayListOf()

    override fun isShearable(
        item: ItemStack?,
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ): Boolean = true

    override fun onSheared(
        item: ItemStack?,
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
        fortune: Int,
    ): ArrayList<ItemStack> = arrayListOf(ItemStack(this))

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
        side: Int,
    ): IIcon {
        val leaf = data(world, x, y, z) ?: return super.getIcon(world, x, y, z, side)
        return leaf.source.getIcon(side, leaf.sourceMetadata) ?: super.getIcon(world, x, y, z, side)
    }

    @SideOnly(Side.CLIENT)
    override fun colorMultiplier(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ): Int {
        val foliage = world.getBiomeGenForCoords(x, z).getBiomeFoliageColor(x, y, z)
        val progress = progressPercent(world, x, y, z) / 100.0
        val whitening = progress * progress

        fun tint(shift: Int): Int {
            val channel = foliage shr shift and 255
            return (channel + (255 - channel) * whitening).toInt()
        }
        return (tint(16) shl 16) or (tint(8) shl 8) or tint(0)
    }

    private fun data(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ): InfestedLeafData? = world.getTileEntity(x, y, z) as? InfestedLeafData
}

internal class InfestedLeafData : TileEntity() {
    var source: Block = Blocks.leaves
        private set

    var sourceMetadata = 0
        private set

    private var elapsed: Int? = null

    val progress: Int
        get() = (elapsed ?: elapsedFor(getBlockMetadata())) / TICKS_PER_PERCENT

    fun setSource(
        block: Block,
        metadata: Int,
    ) {
        source = block
        sourceMetadata = metadata
        elapsed = 0
        markDirty()
        worldObj.markBlockForUpdate(xCoord, yCoord, zCoord)
    }

    override fun updateEntity() {
        val world = worldObj
        if (world.isRemote || progress >= 100) return
        val block = getBlockType() as? InfestedLeaves ?: return
        val ticks = (elapsed ?: elapsedFor(getBlockMetadata())) + 1
        elapsed = ticks
        markDirty()
        if (ticks % TICKS_PER_PERCENT == 0) {
            if (progress >= 100) {
                world.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, MATURE, 3)
            } else {
                world.markBlockForUpdate(xCoord, yCoord, zCoord)
                if (progress > 15 && progress % SPREAD_INTERVAL_PERCENT == 0) {
                    block.spread(world, xCoord, yCoord, zCoord)
                }
            }
        }
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setString("LeafBlock", Block.blockRegistry.getNameForObject(source))
        tag.setInteger("LeafMetadata", sourceMetadata)
        elapsed?.let { tag.setInteger("InfestationTicks", it) }
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        val leaf = Block.blockRegistry.getObject(tag.getString("LeafBlock")) as? Block
        source = leaf?.takeUnless { it === Blocks.air || it is InfestedLeaves } ?: Blocks.leaves
        sourceMetadata = tag.getInteger("LeafMetadata").coerceIn(0, 15)
        elapsed =
            if (tag.hasKey("InfestationTicks")) {
                tag.getInteger("InfestationTicks").coerceIn(0, MATURE_TICKS)
            } else {
                null
            }
    }

    override fun shouldRefresh(
        oldBlock: Block,
        newBlock: Block,
        oldMeta: Int,
        newMeta: Int,
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): Boolean = oldBlock !== newBlock

    override fun getDescriptionPacket(): S35PacketUpdateTileEntity =
        S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, NBTTagCompound().also(::writeToNBT))

    override fun onDataPacket(
        net: NetworkManager,
        packet: S35PacketUpdateTileEntity,
    ) {
        readFromNBT(packet.func_148857_g())
        worldObj.markBlockRangeForRenderUpdate(xCoord, yCoord, zCoord, xCoord, yCoord, zCoord)
    }
}

private fun elapsedFor(metadata: Int): Int =
    if (metadata == MATURE) {
        MATURE_TICKS
    } else {
        (metadata - START).coerceIn(0, LEGACY_PROGRESS_STEPS - 1) * MATURE_TICKS /
            LEGACY_PROGRESS_STEPS
    }
