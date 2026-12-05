package ooen.transmutatio

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.enchantment.Enchantment
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.IIcon
import net.minecraft.world.World
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.EnchantableVesselBlock
import ooen.fundamentum.PlantInputs
import ooen.fundamentum.VanillaWood
import ooen.useProcessingInput

private const val WOOD_CRUCIBLE_HARDNESS = 1.5f
internal const val PLANT_WATER_YIELD = BUCKET_VOLUME / 4
private const val WOOD_CRUCIBLE_RATE = 5

internal class Crucible(private val wood: VanillaWood?) :
    EnchantableVesselBlock(if (wood == null) Material.rock else Material.wood) {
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

    override fun removedByPlayer(
        world: World,
        player: EntityPlayer,
        x: Int,
        y: Int,
        z: Int,
        willHarvest: Boolean,
    ): Boolean {
        val contents =
            if (world.isRemote) null else world.getTileEntity(x, y, z) as? CrucibleContents
        if (contents?.collectContents(player) == false) return false
        return willHarvest || super.removedByPlayer(world, player, x, y, z, false)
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
            val contents = world.getTileEntity(x, y, z) as? CrucibleContents
            for (slot in listOf(CRUCIBLE_INPUT, CRUCIBLE_OUTPUT)) {
                contents?.getStackInSlot(slot)?.let { dropBlockAsItem(world, x, y, z, it) }
            }
        }
        super.breakBlock(world, x, y, z, block, metadata)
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
}
