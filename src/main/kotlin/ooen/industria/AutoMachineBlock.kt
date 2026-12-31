package ooen.industria

import com.cleanroommc.modularui.factory.GuiFactories
import com.gtnewhorizon.gtnhlib.api.IBlockWithOutlineShape
import com.gtnewhorizon.gtnhlib.api.OutlineShape
import com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatUtil
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.particle.EffectRenderer
import net.minecraft.client.particle.EntityDiggingFX
import net.minecraft.entity.Entity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.IIcon
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import ooen.vessel.BlockInspectionContext
import ooen.vessel.InspectableBlock
import ooen.vessel.inspectionText

private const val LEG_INNER = 1.0 / 16
private const val LEG_OUTER = 2.0 / 16
private const val LEG_FAR_INNER = 14.0 / 16
private const val LEG_FAR_OUTER = 15.0 / 16
private const val FRAME_BOTTOM = 10.0 / 16
private const val SCREEN_HEIGHT = 11.0 / 16
private const val DESTROY_PARTICLE_GRID = 4

private val AUTO_SIEVE_FRAME: List<AxisAlignedBB> =
    listOf(
        AxisAlignedBB.getBoundingBox(
            LEG_INNER,
            0.0,
            LEG_INNER,
            LEG_OUTER,
            SCREEN_HEIGHT,
            LEG_OUTER,
        ),
        AxisAlignedBB.getBoundingBox(
            LEG_FAR_INNER,
            0.0,
            LEG_INNER,
            LEG_FAR_OUTER,
            SCREEN_HEIGHT,
            LEG_OUTER,
        ),
        AxisAlignedBB.getBoundingBox(
            LEG_INNER,
            0.0,
            LEG_FAR_INNER,
            LEG_OUTER,
            SCREEN_HEIGHT,
            LEG_FAR_OUTER,
        ),
        AxisAlignedBB.getBoundingBox(
            LEG_FAR_INNER,
            0.0,
            LEG_FAR_INNER,
            LEG_FAR_OUTER,
            SCREEN_HEIGHT,
            LEG_FAR_OUTER,
        ),
        AxisAlignedBB.getBoundingBox(0.0, FRAME_BOTTOM, 0.0, 1.0, 1.0, LEG_INNER),
        AxisAlignedBB.getBoundingBox(0.0, FRAME_BOTTOM, LEG_FAR_OUTER, 1.0, 1.0, 1.0),
        AxisAlignedBB.getBoundingBox(
            0.0,
            FRAME_BOTTOM,
            LEG_INNER,
            LEG_INNER,
            1.0,
            LEG_FAR_OUTER,
        ),
        AxisAlignedBB.getBoundingBox(
            LEG_FAR_OUTER,
            FRAME_BOTTOM,
            LEG_INNER,
            1.0,
            1.0,
            LEG_FAR_OUTER,
        ),
    )

private val AUTO_SIEVE_COLLISION_PARTS: List<AxisAlignedBB> =
    AUTO_SIEVE_FRAME +
        AxisAlignedBB.getBoundingBox(
            LEG_INNER,
            FRAME_BOTTOM,
            LEG_INNER,
            LEG_FAR_OUTER,
            SCREEN_HEIGHT,
            LEG_FAR_OUTER,
        )

internal val AUTO_SIEVE_OUTLINE: OutlineShape =
    OutlineShape.of(
        AUTO_SIEVE_FRAME +
            AxisAlignedBB.getBoundingBox(
                LEG_INNER,
                SCREEN_HEIGHT,
                LEG_INNER,
                LEG_FAR_OUTER,
                SCREEN_HEIGHT,
                LEG_FAR_OUTER,
            )
    )

private val FULL_CUBE_OUTLINE: OutlineShape =
    OutlineShape.of(listOf(AxisAlignedBB.getBoundingBox(0.0, 0.0, 0.0, 1.0, 1.0, 1.0)))

internal open class AutoMachineBlock(
    id: String,
    private val createTile: () -> AutoMachineTile<*>,
    private val customRenderer: Boolean = false,
    private val outline: OutlineShape = FULL_CUBE_OUTLINE,
) : Block(Material.iron), InspectableBlock, IBlockWithOutlineShape {
    override fun writeInspectionData(
        context: BlockInspectionContext,
        tag: NBTTagCompound,
    ) {
        val machine = context.tile as? AutoMachineTile<*> ?: return
        val status = machine.status
        tag.setInteger("OoenEnergy", machine.getEnergyStored(ForgeDirection.UNKNOWN))
        tag.setString("OoenPowerKey", machine.spec.power.kind.wailaTooltipKey)
        tag.setInteger("OoenMaxEnergy", machine.getMaxEnergyStored(ForgeDirection.UNKNOWN))
        tag.setInteger("OoenProgress", (machine.progress * 100).toInt())
        tag.setBoolean("OoenOutputBlocked", status == MachineStatus.OUTPUT_BLOCKED)
        tag.setInteger("OoenStatus", status.ordinal)
        tag.setString("OoenStatusKey", machine.spec.statusLangKey(status))
    }

    override fun appendInspectionTooltip(
        context: BlockInspectionContext,
        tooltip: MutableList<String>,
    ) {
        val tag = context.nbt ?: return
        if (!tag.hasKey("OoenEnergy")) return
        val powerKey = tag.getString("OoenPowerKey").ifEmpty { "ooen.machine.energy" }
        tooltip.add(
            inspectionText(
                powerKey,
                NumberFormatUtil.formatNumber(tag.getInteger("OoenEnergy")),
                NumberFormatUtil.formatNumber(tag.getInteger("OoenMaxEnergy")),
            )
        )
        if (tag.hasKey("OoenStatus")) {
            val status =
                MachineStatus.entries.getOrNull(tag.getInteger("OoenStatus")) ?: MachineStatus.IDLE
            if (status == MachineStatus.RUNNING) {
                tooltip.add(inspectionText("ooen.machine.progress", tag.getInteger("OoenProgress")))
            } else {
                val statusKey = tag.getString("OoenStatusKey").ifEmpty { status.langKey }
                tooltip.add(inspectionText(statusKey))
            }
        } else if (tag.getBoolean("OoenOutputBlocked")) {
            tooltip.add(inspectionText("ooen.machine.output_blocked"))
        } else {
            tooltip.add(inspectionText("ooen.machine.progress", tag.getInteger("OoenProgress")))
        }
    }

    init {
        setBlockName("ooen.$id")
        setBlockTextureName("iron_block")
        setHardness(3f)
        setStepSound(soundTypeMetal)
        setHarvestLevel("pickaxe", 1)
    }

    override fun isOpaqueCube(): Boolean = false

    override fun renderAsNormalBlock(): Boolean = false

    override fun getRenderType(): Int = if (customRenderer) -1 else 0

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        side: Int,
        metadata: Int,
    ): IIcon = blockIcon

    @SideOnly(Side.CLIENT)
    override fun addDestroyEffects(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        meta: Int,
        effectRenderer: EffectRenderer,
    ): Boolean {
        if (world.getBlock(x, y, z) === this) return false
        for (ix in 0..<DESTROY_PARTICLE_GRID) {
            for (iy in 0..<DESTROY_PARTICLE_GRID) {
                for (iz in 0..<DESTROY_PARTICLE_GRID) {
                    val px = x + (ix + 0.5) / DESTROY_PARTICLE_GRID
                    val py = y + (iy + 0.5) / DESTROY_PARTICLE_GRID
                    val pz = z + (iz + 0.5) / DESTROY_PARTICLE_GRID
                    val fx =
                        EntityDiggingFX(
                                world,
                                px,
                                py,
                                pz,
                                px - x - 0.5,
                                py - y - 0.5,
                                pz - z - 0.5,
                                this,
                                meta,
                            )
                            .applyColourMultiplier(x, y, z)
                    fx.setParticleIcon(blockIcon)
                    effectRenderer.addEffect(fx)
                }
            }
        }
        return true
    }

    override fun getOutlineShape(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): OutlineShape = outline

    override fun addCollisionBoxesToList(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        mask: AxisAlignedBB,
        list: MutableList<AxisAlignedBB>,
        collidingEntity: Entity?,
    ) {
        if (outline !== AUTO_SIEVE_OUTLINE) {
            super.addCollisionBoxesToList(world, x, y, z, mask, list, collidingEntity)
            return
        }
        for (part in AUTO_SIEVE_COLLISION_PARTS) {
            val box = part.getOffsetBoundingBox(x.toDouble(), y.toDouble(), z.toDouble())
            if (mask.intersectsWith(box)) list.add(box)
        }
    }

    override fun hasTileEntity(metadata: Int): Boolean = true

    override fun createTileEntity(
        world: World,
        metadata: Int,
    ): AutoMachineTile<*> = createTile()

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
        val tile = world.getTileEntity(x, y, z) as? AutoMachineTile<*> ?: return false
        if (player is EntityPlayerMP && !world.isRemote && tile.isUseableByPlayer(player)) {
            GuiFactories.tileEntity().open(player, tile)
        }
        return true
    }

    override fun breakBlock(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        block: Block,
        metadata: Int,
    ) {
        if (!world.isRemote) {
            val tile = world.getTileEntity(x, y, z) as? AutoMachineTile<*>
            tile?.removeContents()?.forEach { dropBlockAsItem(world, x, y, z, it) }
        }
        super.breakBlock(world, x, y, z, block, metadata)
    }
}
