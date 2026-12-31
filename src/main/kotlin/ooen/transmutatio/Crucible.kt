package ooen.transmutatio

import com.gtnewhorizon.gtnhlib.api.IBlockWithOutlineShape
import com.gtnewhorizon.gtnhlib.api.OutlineShape
import com.gtnewhorizon.gtnhlib.blockpos.IBlockPos
import com.gtnewhorizon.gtnhlib.util.data.BlockMeta
import com.gtnewhorizon.gtnhlib.util.data.ImmutableBlockMeta
import com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatUtil
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.enchantment.Enchantment
import net.minecraft.entity.Entity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.IIcon
import net.minecraft.world.World
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.core.VanillaWood
import ooen.core.getBlock
import ooen.core.getBlockMetadata
import ooen.fundamentum.PlantInputs
import ooen.vessel.*

private const val WOOD_CRUCIBLE_HARDNESS = 1.5f
internal const val PLANT_WATER_YIELD = BUCKET_VOLUME / 4
private val WOOD_CRUCIBLE_RATE: Int
    get() = TransmutatioConfig.crucible.woodenMeltRate
internal const val CRUCIBLE_INNER_MIN = 2.0 / 16
internal const val CRUCIBLE_INNER_MAX = 14.0 / 16
private const val CRUCIBLE_NEAR_FOOT_END = 4.0 / 16
private const val CRUCIBLE_FAR_FOOT_START = 12.0 / 16
private const val CRUCIBLE_FOOT_HEIGHT = 3.0 / 16
internal const val CRUCIBLE_BASE = 4.0 / 16

private val CRUCIBLE_PARTS: List<AxisAlignedBB> =
    listOf(
        AxisAlignedBB.getBoundingBox(
            0.0,
            CRUCIBLE_FOOT_HEIGHT,
            0.0,
            1.0,
            1.0,
            CRUCIBLE_INNER_MIN,
        ),
        AxisAlignedBB.getBoundingBox(
            0.0,
            CRUCIBLE_FOOT_HEIGHT,
            CRUCIBLE_INNER_MAX,
            1.0,
            1.0,
            1.0,
        ),
        AxisAlignedBB.getBoundingBox(
            0.0,
            CRUCIBLE_FOOT_HEIGHT,
            CRUCIBLE_INNER_MIN,
            CRUCIBLE_INNER_MIN,
            1.0,
            CRUCIBLE_INNER_MAX,
        ),
        AxisAlignedBB.getBoundingBox(
            CRUCIBLE_INNER_MAX,
            CRUCIBLE_FOOT_HEIGHT,
            CRUCIBLE_INNER_MIN,
            1.0,
            1.0,
            CRUCIBLE_INNER_MAX,
        ),
        AxisAlignedBB.getBoundingBox(
            CRUCIBLE_INNER_MIN,
            CRUCIBLE_FOOT_HEIGHT,
            CRUCIBLE_INNER_MIN,
            CRUCIBLE_INNER_MAX,
            CRUCIBLE_BASE,
            CRUCIBLE_INNER_MAX,
        ),
        AxisAlignedBB.getBoundingBox(
            0.0,
            0.0,
            0.0,
            CRUCIBLE_NEAR_FOOT_END,
            CRUCIBLE_FOOT_HEIGHT,
            CRUCIBLE_INNER_MIN,
        ),
        AxisAlignedBB.getBoundingBox(
            0.0,
            0.0,
            CRUCIBLE_INNER_MIN,
            CRUCIBLE_INNER_MIN,
            CRUCIBLE_FOOT_HEIGHT,
            CRUCIBLE_NEAR_FOOT_END,
        ),
        AxisAlignedBB.getBoundingBox(
            CRUCIBLE_FAR_FOOT_START,
            0.0,
            0.0,
            1.0,
            CRUCIBLE_FOOT_HEIGHT,
            CRUCIBLE_INNER_MIN,
        ),
        AxisAlignedBB.getBoundingBox(
            CRUCIBLE_INNER_MAX,
            0.0,
            CRUCIBLE_INNER_MIN,
            1.0,
            CRUCIBLE_FOOT_HEIGHT,
            CRUCIBLE_NEAR_FOOT_END,
        ),
        AxisAlignedBB.getBoundingBox(
            0.0,
            0.0,
            CRUCIBLE_INNER_MAX,
            CRUCIBLE_NEAR_FOOT_END,
            CRUCIBLE_FOOT_HEIGHT,
            1.0,
        ),
        AxisAlignedBB.getBoundingBox(
            0.0,
            0.0,
            CRUCIBLE_FAR_FOOT_START,
            CRUCIBLE_INNER_MIN,
            CRUCIBLE_FOOT_HEIGHT,
            CRUCIBLE_INNER_MAX,
        ),
        AxisAlignedBB.getBoundingBox(
            CRUCIBLE_FAR_FOOT_START,
            0.0,
            CRUCIBLE_INNER_MAX,
            1.0,
            CRUCIBLE_FOOT_HEIGHT,
            1.0,
        ),
        AxisAlignedBB.getBoundingBox(
            CRUCIBLE_INNER_MAX,
            0.0,
            CRUCIBLE_FAR_FOOT_START,
            1.0,
            CRUCIBLE_FOOT_HEIGHT,
            CRUCIBLE_INNER_MAX,
        ),
    )

private val CRUCIBLE_OUTLINE: OutlineShape = OutlineShape.of(CRUCIBLE_PARTS)

internal class Crucible(private val wood: VanillaWood?) :
    EnchantableVesselBlock(if (wood == null) Material.rock else Material.wood),
    InspectableBlock,
    IBlockWithOutlineShape {
    val isWooden = wood != null
    val capacity: Int
        get() =
            if (isWooden) {
                TransmutatioConfig.crucible.woodenCapacity
            } else {
                PORCELAIN_CRUCIBLE_CAPACITY
            }

    override val vesselEnchantments = listOf(Enchantment.efficiency, Enchantment.fireAspect)

    init {
        if (wood == null) {
            setBlockName("ooen.fired_crucible")
            setHardness(2f)
            setStepSound(soundTypeStone)
            setHarvestLevel("pickaxe", 0)
        } else {
            setBlockName("ooen.wooden_crucible${wood.suffix}")
            setHardness(WOOD_CRUCIBLE_HARDNESS)
            setStepSound(soundTypeWood)
        }
    }

    override fun isOpaqueCube(): Boolean = false

    override fun renderAsNormalBlock(): Boolean = false

    override fun getOutlineShape(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): OutlineShape = CRUCIBLE_OUTLINE

    override fun addCollisionBoxesToList(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        mask: AxisAlignedBB,
        list: MutableList<AxisAlignedBB>,
        collidingEntity: Entity?,
    ) {
        for (part in CRUCIBLE_PARTS) {
            val box = part.getOffsetBoundingBox(x.toDouble(), y.toDouble(), z.toDouble())
            if (mask.intersectsWith(box)) list.add(box)
        }
    }

    override fun hasTileEntity(metadata: Int): Boolean = true

    override fun createTileEntity(
        world: World,
        metadata: Int,
    ): TileEntity = CrucibleContents()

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
        val contents = world.getTileEntity(x, y, z) as? CrucibleContents ?: return false
        val held = player.currentEquippedItem
        return if (held == null) {
            contents.collectSlot(if (player.isSneaking) CRUCIBLE_INPUT else CRUCIBLE_OUTPUT, player)
        } else {
            contents.useProcessingInput(player, held, side, contents::accepts, contents::addInput)
        }
    }

    fun inputOutput(stack: ItemStack): FluidStack? =
        if (isWooden) {
            if (PlantInputs.accepts(stack)) {
                FluidStack(FluidRegistry.WATER, PLANT_WATER_YIELD)
            } else {
                null
            }
        } else {
            CrucibleInputs.output(stack)
        }

    fun rate(below: ImmutableBlockMeta): Int =
        if (isWooden) {
            WOOD_CRUCIBLE_RATE
        } else {
            CrucibleHeat.rate(below.block, below.blockMeta)
        }

    fun rate(
        world: World,
        pos: IBlockPos,
    ): Int {
        val below = pos.down()
        return rate(BlockMeta(world.getBlock(below), world.getBlockMetadata(below)))
    }

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) {
        if (!isWooden) blockIcon = register.registerIcon("ooen_transmutatio:fired_crucible")
    }

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        side: Int,
        metadata: Int,
    ): IIcon {
        val wood = wood ?: return blockIcon
        return wood.log.getIcon(2, wood.logMetadata)
    }

    override fun writeInspectionData(
        context: BlockInspectionContext,
        tag: NBTTagCompound,
    ) {
        val contents = context.tile as? CrucibleContents ?: return
        writeBufferedInput(tag, contents.getStackInSlot(CRUCIBLE_INPUT))
    }

    override fun appendInspectionTooltip(
        context: BlockInspectionContext,
        tooltip: MutableList<String>,
    ) {
        val contents = context.tile as? CrucibleContents ?: return
        val product = contents.product
        if (product != null) {
            tooltip.add(inspectionText("ooen.tooltip.output", product.displayName))
        } else {
            contents.fluid?.let {
                val name = it.getLocalizedName(FluidStack(it, 1))
                tooltip.add(
                    inspectionText(
                        "ooen.crucible.liquid",
                        name,
                        NumberFormatUtil.formatNumber(contents.fluidAmount),
                        NumberFormatUtil.formatFluid(capacity),
                    )
                )
            }
        }
        contents.witchWaterProgress?.let { tooltip.add(inspectionText("ooen.barrel.brewing", it)) }
        if (contents.pending > 0) {
            val heatRate = contents.effectiveMeltRate(context.world, context.pos, this)
            tooltip.add(
                inspectionText(
                    "ooen.crucible.pending",
                    NumberFormatUtil.formatFluid(contents.pending),
                    NumberFormatUtil.formatFluid(heatRate),
                )
            )
        }
        appendBufferedInput(context.nbt, tooltip)
    }
}
