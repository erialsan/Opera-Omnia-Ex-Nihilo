@file:Suppress("DEPRECATION") // Keep GTNHLib 0.12.11+ compatibility for BlockPropertyRegistry.

package ooen.industria.rotation

import com.gtnewhorizon.gtnhlib.blockstate.properties.AxisBlockProperty.AbstractAxisBlockProperty
import com.gtnewhorizon.gtnhlib.blockstate.registry.BlockPropertyRegistry
import com.gtnewhorizon.gtnhlib.geometry.Axis
import com.gtnewhorizon.gtnhlib.util.DirectionUtil
import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.AxisAlignedBB
import net.minecraft.world.IBlockAccess
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import ooen.fundamentum.Fundamentum

private var staticRenderId = -1

private const val PLACE_FROM_YAW = 2
// Matches stone_axle.obj cross-section [-0.1875, 0.1875] at Creatio's 1.0 scale.
private const val AXLE_EDGE = 0.3125f
private const val WHEEL_EDGE = 0.375f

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

internal class RotaryBlock(val part: RotaryPart) : Block(part.material) {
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
        return RotationAxis.entries.firstOrNull { it.connects(face) }?.ordinal ?: PLACE_FROM_YAW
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
        val facing = DirectionUtil.yawToDirection(placer.rotationYaw)
        val axis = RotationAxis.entries.first { it.connects(facing) }.ordinal
        world.setBlockMetadataWithNotify(x, y, z, axis, 3)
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
            RotaryPart.WHEEL -> {
                val x = if (axis == RotationAxis.X) WHEEL_EDGE else 0f
                val z = if (axis == RotationAxis.Z) WHEEL_EDGE else 0f
                setBlockBounds(x, 0f, z, 1f - x, 1f, 1f - z)
            }

            RotaryPart.AXLE -> {
                val x = if (axis == RotationAxis.Z) AXLE_EDGE else 0f
                val z = if (axis == RotationAxis.X) AXLE_EDGE else 0f
                setBlockBounds(x, AXLE_EDGE, z, 1f - x, 1f - AXLE_EDGE, 1f - z)
            }

            else -> {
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

internal object RotaryAxisProperty : AbstractAxisBlockProperty("axis") {
    override fun isValidAxis(value: Axis): Boolean = value == Axis.X || value == Axis.Z

    override fun needsExisting(): Boolean = false

    override fun getMeta(
        value: Axis,
        existing: Int,
    ): Int =
        when (value) {
            Axis.X -> RotationAxis.X.ordinal
            Axis.Z -> RotationAxis.Z.ordinal
            else -> existing
        }

    override fun getValue(meta: Int): Axis =
        if (RotationAxis.from(meta) == RotationAxis.X) Axis.X else Axis.Z
}

internal fun registerRotaryMachines(side: Side) {
    BlockPropertyRegistry.registerProperty(RotaryBlock::class.java, RotaryAxisProperty)
    val parts =
        RotaryPart.entries.associateWith { part ->
            RotaryBlock(part).also { GameRegistry.registerBlock(it, part.id) }
        }
    GameRegistry.registerTileEntity(RotaryWheel::class.java, "ooen_industria:waterwheel")
    GameRegistry.registerTileEntity(RotaryGrinder::class.java, "ooen_industria:rotary_grinder")
    GameRegistry.registerTileEntity(RotarySifter::class.java, "ooen_industria:rotary_sifter")
    if (side.isClient) staticRenderId = CreatioRotaryRenderer.register(parts.values)
}
