package ooen.fundamentum

import com.gtnewhorizon.gtnhlib.api.blockstate.IBlockWithProperties
import com.gtnewhorizon.gtnhlib.api.blockstate.MetaProperty
import com.gtnewhorizon.gtnhlib.api.blockstate.PropertyDefinition
import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import com.gtnewhorizon.gtnhlib.blockpos.IBlockPos
import com.gtnewhorizon.gtnhlib.client.renderer.cel.api.util.ColorMixer
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.util.*
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.IIcon
import net.minecraft.world.IBlockAccess
import net.minecraft.world.World
import net.minecraftforge.common.IShearable
import net.minecraftforge.oredict.OreDictionary
import ooen.core.blockExists
import ooen.core.blockPos
import ooen.core.getBlock
import ooen.core.getBlockMetadata
import ooen.core.getTileEntity
import ooen.core.setBlock
import ooen.core.setBlockMetadataWithNotify
import ooen.vessel.BlockInspectionContext
import ooen.vessel.InspectableBlock
import ooen.vessel.SyncedTileEntity
import ooen.vessel.inspectionText

private const val MATURE = 1
private const val START = 2
private val TICKS_PER_PERCENT: Int
    get() = FundamentumConfig.infestedLeaves.ticksPerPercent
private val MATURE_TICKS: Int
    get() = 100 * TICKS_PER_PERCENT
private const val LEAF_HARDNESS = 0.2f
private const val STRING_CHANCE_DIVISOR_WITHOUT_CROOK = 40_000f
private const val SPREAD_INTERVAL_PERCENT = 5

internal val INFESTED_MATURE: MetaProperty<Boolean> =
    MetaProperty.ofBoolean("mature", MetaProperty.bit(0))

internal class InfestedLeaves :
    Block(Material.leaves), IShearable, InspectableBlock, IBlockWithProperties {
    override fun defineProperties(builder: PropertyDefinition.Builder) {
        builder.add(INFESTED_MATURE)
    }

    override fun appendInspectionTooltip(
        context: BlockInspectionContext,
        tooltip: MutableList<String>,
    ) {
        tooltip.add(
            inspectionText(
                "ooen.infested_leaves.progress",
                progressPercent(context.world, context.pos),
            )
        )
    }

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
        val pos = BlockPos(x, y, z)
        if (progressPercent(world, pos) > FundamentumConfig.infestedLeaves.spreadMinPercent) {
            spread(world, pos)
        }
    }

    fun spread(
        world: World,
        pos: IBlockPos,
    ) {
        for (target in
            BlockPos.getAllInBox(
                pos.x - 1,
                pos.y - 1,
                pos.z - 1,
                pos.x + 1,
                pos.y + 1,
                pos.z + 1,
            )) {
            if (
                canInfest(world, target) &&
                    world.rand.nextFloat() <= FundamentumConfig.infestedLeaves.spreadChance &&
                    infest(world, target)
            ) {
                return
            }
        }
    }

    fun canInfest(
        world: World,
        pos: IBlockPos,
    ): Boolean {
        if (pos.y !in 0..<world.height || !world.blockExists(pos)) return false
        val block = world.getBlock(pos)
        return when {
            block === this || block === Blocks.air -> {
                false
            }

            block.isLeaves(world, pos.x, pos.y, pos.z) -> {
                true
            }

            else -> {
                Item.getItemFromBlock(block)?.let { item ->
                    val stack = ItemStack(item, 1, block.damageDropped(world.getBlockMetadata(pos)))
                    OreDictionary.getOres("treeLeaves", false).any {
                        OreDictionary.itemMatches(it, stack, false)
                    }
                } == true
            }
        }
    }

    fun infest(
        world: World,
        pos: IBlockPos,
    ): Boolean {
        if (!canInfest(world, pos)) return false
        val source = world.getBlock(pos)
        val metadata = world.getBlockMetadata(pos)
        if (!world.setBlock(pos, this, START, 3)) return false
        data(world, pos)?.setSource(source, metadata)
        return true
    }

    fun progressPercent(
        world: IBlockAccess,
        pos: IBlockPos,
    ): Int = data(world, pos)?.progress ?: 0

    override fun onBlockHarvested(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        meta: Int,
        player: EntityPlayer,
    ) {
        if (world.isRemote || player.capabilities.isCreativeMode) return
        val progress = progressPercent(world, BlockPos(x, y, z))
        val count =
            if (Fundamentum.useCrook(player)) {
                if (world.rand.nextFloat() < progress / 100f) world.rand.nextInt(3) else 0
            } else {
                if (world.rand.nextFloat() < progress / STRING_CHANCE_DIVISOR_WITHOUT_CROOK) {
                    1
                } else {
                    0
                }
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
        val leaf = data(world, BlockPos(x, y, z)) ?: return super.getIcon(world, x, y, z, side)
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
        val progress = progressPercent(world, BlockPos(x, y, z)) / 100.0
        val whitening = (progress * progress).toFloat()
        return ColorMixer.mix(0xFFFFFF, foliage, whitening) and 0xFFFFFF
    }

    private fun data(
        world: IBlockAccess,
        pos: IBlockPos,
    ): InfestedLeafData? = world.getTileEntity(pos) as? InfestedLeafData
}

internal class InfestedLeafData : SyncedTileEntity() {
    var source: Block = Blocks.leaves
        private set

    var sourceMetadata = 0
        private set

    private var elapsed = 0

    val progress: Int
        get() = (elapsed / TICKS_PER_PERCENT).coerceIn(0, 100)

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
        if (world.isRemote) return
        if (progress >= 100) {
            if (blockMetadata != MATURE) world.setBlockMetadataWithNotify(blockPos(), MATURE, 3)
        } else {
            val block = getBlockType() as? InfestedLeaves ?: return
            elapsed++
            if (elapsed % TICKS_PER_PERCENT == 0) advancePercent(world, block)
        }
    }

    private fun advancePercent(
        world: World,
        block: InfestedLeaves,
    ) {
        markDirty()
        val pos = blockPos()
        if (progress >= 100) {
            world.setBlockMetadataWithNotify(pos, MATURE, 3)
        } else {
            world.markBlockForUpdate(pos.x, pos.y, pos.z)
            if (
                progress > FundamentumConfig.infestedLeaves.spreadMinPercent &&
                    progress % SPREAD_INTERVAL_PERCENT == 0
            ) {
                block.spread(world, pos)
            }
        }
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setString("LeafBlock", Block.blockRegistry.getNameForObject(source))
        tag.setInteger("LeafMetadata", sourceMetadata)
        tag.setInteger("InfestationTicks", elapsed)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        val leaf = Block.blockRegistry.getObject(tag.getString("LeafBlock")) as? Block
        source = leaf?.takeUnless { it === Blocks.air || it is InfestedLeaves } ?: Blocks.leaves
        sourceMetadata = tag.getInteger("LeafMetadata").coerceIn(0, 15)
        elapsed = tag.getInteger("InfestationTicks").coerceIn(0, MATURE_TICKS)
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
}
