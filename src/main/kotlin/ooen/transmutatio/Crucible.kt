package ooen.transmutatio

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.enchantment.Enchantment
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.IIcon
import net.minecraft.world.World
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.fundamentum.PlantInputs
import ooen.fundamentum.VanillaWood
import ooen.vessel.BlockInspectionContext
import ooen.vessel.EnchantableVesselBlock
import ooen.vessel.InspectableBlock
import ooen.vessel.appendBufferedInput
import ooen.vessel.inspectionText
import ooen.vessel.useProcessingInput
import ooen.vessel.writeBufferedInput

private const val WOOD_CRUCIBLE_HARDNESS = 1.5f
internal const val PLANT_WATER_YIELD = BUCKET_VOLUME / 4
private const val WOOD_CRUCIBLE_RATE = 5

internal class Crucible(private val wood: VanillaWood?) :
    EnchantableVesselBlock(if (wood == null) Material.rock else Material.wood), InspectableBlock {
    val isWooden = wood != null
    val capacity = if (isWooden) BUCKET_VOLUME else PORCELAIN_CRUCIBLE_CAPACITY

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

    override fun getRenderType(): Int = Transmutatio.crucibleRenderType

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

    fun rate(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): Int =
        if (isWooden) {
            WOOD_CRUCIBLE_RATE
        } else {
            CrucibleHeat.rate(world.getBlock(x, y - 1, z), world.getBlockMetadata(x, y - 1, z))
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
                    inspectionText("ooen.crucible.liquid", name, contents.fluidAmount, capacity)
                )
            }
        }
        contents.witchWaterProgress?.let { tooltip.add(inspectionText("ooen.barrel.brewing", it)) }
        if (contents.pending > 0) {
            val heatRate = rate(context.world, context.x, context.y, context.z)
            tooltip.add(inspectionText("ooen.crucible.pending", contents.pending, heatRate))
        }
        appendBufferedInput(context.nbt, tooltip)
    }
}
