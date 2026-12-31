package ooen.industria.rotation

import com.gtnewhorizon.gtnhlib.api.blockstate.IBlockWithProperties
import com.gtnewhorizon.gtnhlib.api.blockstate.MetaProperty
import com.gtnewhorizon.gtnhlib.api.blockstate.PropertyDefinition
import com.gtnewhorizon.gtnhlib.util.DirectionUtil
import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import kotlin.math.abs
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.AxisAlignedBB
import net.minecraft.world.IBlockAccess
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import ooen.fundamentum.Fundamentum
import ooen.vessel.BlockInspectionContext
import ooen.vessel.InspectableBlock
import ooen.vessel.appendBufferedInput
import ooen.vessel.inspectionText
import ooen.vessel.writeBufferedInput

private var staticRenderId = -1

private const val PLACE_FROM_YAW = 4
// Matches stone_axle.obj cross-section [-0.1875, 0.1875] at Creatio's 1.0 scale.
private const val AXLE_EDGE = 0.3125f

internal enum class RotaryPart(
    val id: String,
    val material: Material,
    val texture: String,
    val machine: (() -> RotaryMachine)? = null,
) {
    WHEEL("waterwheel", Material.wood, "planks_oak"),
    AXLE("stone_axle", Material.rock, "cobblestone"),
    GRINDER("rotary_grinder", Material.rock, "cobblestone", ::RotaryGrinder),
    SIFTER("rotary_sifter", Material.wood, "planks_oak", ::RotarySifter),
}

internal val ROTARY_FACING: MetaProperty<RotaryFacing> =
    MetaProperty.ofEnum(
        "facing",
        MetaProperty.bits(0, 1),
        RotaryFacing.SOUTH,
        RotaryFacing.EAST,
        RotaryFacing.NORTH,
        RotaryFacing.WEST,
    )

internal class RotaryBlock(val part: RotaryPart) :
    Block(part.material), InspectableBlock, IBlockWithProperties {
    override fun writeInspectionData(
        context: BlockInspectionContext,
        tag: NBTTagCompound,
    ) {
        val machine = context.tile as? RotaryMachine
        if (machine != null) {
            tag.setInteger("OoenTorque", machine.currentTorque)
            if (machine is RotarySifter) {
                tag.setBoolean("OoenNeedsSieve", !machine.hasSieveAbove())
            }
            writeBufferedInput(tag, machine.inputStack)
            tag.setInteger("OoenOutputSlots", machine.occupiedOutputCount)
        } else {
            val meta = context.world.getBlockMetadata(context.pos.x, context.pos.y, context.pos.z)
            tag.setInteger(
                "OoenTorque",
                abs(context.world.rotaryPower(context.pos, RotationAxis.from(meta))),
            )
        }
    }

    override fun appendInspectionTooltip(
        context: BlockInspectionContext,
        tooltip: MutableList<String>,
    ) {
        val tag = context.nbt ?: return
        if (tag.getBoolean("OoenNeedsSieve")) {
            tooltip.add(inspectionText("ooen.rotary.needs_sieve"))
        }
        if (tag.hasKey("OoenTorque")) {
            val torque = tag.getInteger("OoenTorque")
            tooltip.add(
                if (torque > 0) {
                    inspectionText("ooen.rotary.torque", torque)
                } else {
                    inspectionText("ooen.rotary.no_torque")
                }
            )
        }
        appendBufferedInput(tag, tooltip)
        val outputs = tag.getInteger("OoenOutputSlots")
        if (outputs > 0) tooltip.add(inspectionText("ooen.rotary.output_slots", outputs))
    }

    override fun defineProperties(builder: PropertyDefinition.Builder) {
        builder.add(ROTARY_FACING)
    }

    val conducts: Boolean
        get() = part.machine == null

    init {
        setBlockName("ooen.${part.id}")
        setBlockTextureName(part.texture)
        setHardness(2f)
        setStepSound(if (part.material === Material.wood) soundTypeWood else soundTypeStone)
        setCreativeTab(Fundamentum.creativeTab)
    }

    override fun isOpaqueCube(): Boolean = false

    override fun renderAsNormalBlock(): Boolean = false

    override fun getRenderType(): Int = if (part == RotaryPart.WHEEL) -1 else staticRenderId

    override fun hasTileEntity(metadata: Int): Boolean = part != RotaryPart.AXLE

    override fun createTileEntity(
        world: World,
        metadata: Int,
    ): TileEntity? = if (part == RotaryPart.WHEEL) RotaryWheel() else part.machine?.invoke()

    override fun onBlockPlaced(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        side: Int,
        hitX: Float,
        hitY: Float,
        hitZ: Float,
        metadata: Int,
    ): Int {
        val face = ForgeDirection.getOrientation(side)
        return RotaryFacing.fromDirection(face.opposite)?.ordinal ?: PLACE_FROM_YAW
    }

    override fun onBlockPlacedBy(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        placer: EntityLivingBase,
        stack: ItemStack,
    ) {
        if (world.getBlockMetadata(x, y, z) != PLACE_FROM_YAW) return
        val look = DirectionUtil.yawToDirection(placer.rotationYaw)
        val facing =
            RotaryFacing.fromDirection(look.opposite)?.ordinal ?: RotaryFacing.SOUTH.ordinal
        world.setBlockMetadataWithNotify(x, y, z, facing, 3)
        world.getTileEntity(x, y, z)?.updateContainingBlockInfo()
    }

    override fun setBlockBoundsBasedOnState(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ) = setBoundsFor(RotationAxis.from(world.getBlockMetadata(x, y, z)))

    override fun getCollisionBoundingBoxFromPool(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): AxisAlignedBB? {
        setBlockBoundsBasedOnState(world, x, y, z)
        return super.getCollisionBoundingBoxFromPool(world, x, y, z)
    }

    override fun setBlockBoundsForItemRender() = setBoundsFor(RotationAxis.Z)

    private fun setBoundsFor(axis: RotationAxis) {
        when (part) {
            RotaryPart.AXLE -> {
                val x = if (axis == RotationAxis.Z) AXLE_EDGE else 0f
                val z = if (axis == RotationAxis.X) AXLE_EDGE else 0f
                setBlockBounds(x, AXLE_EDGE, z, 1f - x, 1f - AXLE_EDGE, 1f - z)
            }

            else -> {
                // waterwheel_centered.obj spans [-1, 1] x [-1, 1] x [-0.5, 0.5] (full 1x1x1 block).
                setBlockBounds(0f, 0f, 0f, 1f, 1f, 1f)
            }
        }
    }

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
        val machine = world.getTileEntity(x, y, z) as? RotaryMachine ?: return false
        return machine.interact(player)
    }

    override fun breakBlock(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        block: Block,
        metadata: Int,
    ) {
        val machine = world.getTileEntity(x, y, z) as? RotaryMachine
        if (!world.isRemote && machine != null) {
            for (slot in 0..<machine.sizeInventory) {
                machine.getStackInSlot(slot)?.let { dropBlockAsItem(world, x, y, z, it) }
            }
        }
        super.breakBlock(world, x, y, z, block, metadata)
    }
}

internal fun registerRotaryMachines(side: Side) {
    val parts =
        RotaryPart.entries.associateWith { part ->
            RotaryBlock(part).also { GameRegistry.registerBlock(it, part.id) }
        }
    GameRegistry.registerTileEntity(RotaryWheel::class.java, "ooen_industria:waterwheel")
    GameRegistry.registerTileEntity(RotaryGrinder::class.java, "ooen_industria:rotary_grinder")
    GameRegistry.registerTileEntity(RotarySifter::class.java, "ooen_industria:rotary_sifter")
    if (side.isClient) staticRenderId = CreatioRotaryRenderer.register(parts.values)
}
