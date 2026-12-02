package ooen.transmutatio

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.item.ItemStack
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.IIcon
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import ooen.collectBlockOutput
import ooen.exchangeBucket
import ooen.fundamentum.PlantInputs
import ooen.fundamentum.VanillaWood
import ooen.isEmptyBucket

private const val WOOD_CRUCIBLE_HARDNESS = 1.5f
private const val PLANT_WATER_YIELD = BUCKET_VOLUME / 4
private const val WOOD_CRUCIBLE_RATE = 5

internal class Crucible(private val wood: VanillaWood?) :
    Block(if (wood == null) Material.rock else Material.wood) {
    val isWooden = wood != null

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
        if (held == null) {
            if (!player.isSneaking || contents.getStackInSlot(CRUCIBLE_INPUT) == null) return false
            if (!world.isRemote) {
                contents.getStackInSlotOnClosing(CRUCIBLE_INPUT)?.let {
                    player.collectBlockOutput(world, x, y, z, it)
                }
            }
            return true
        }
        if (held.stackSize <= 0) return false
        if (held.isEmptyBucket()) {
            if (!world.isRemote && contents.fluidAmount >= BUCKET_VOLUME) {
                val direction = ForgeDirection.getOrientation(side)
                val liquid = contents.drain(direction, BUCKET_VOLUME, false) ?: return true
                val filled = FluidContainerRegistry.fillFluidContainer(liquid, held) ?: return true
                val amount =
                    FluidContainerRegistry.getFluidForFilledItem(filled)?.amount ?: return true
                contents.drain(direction, amount, true)
                player.exchangeBucket(held, filled)
            }
            return true
        }
        if (!accepts(held)) return false
        if (!world.isRemote && contents.addInput(held) && !player.capabilities.isCreativeMode) {
            held.stackSize--
        }
        return true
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

    fun accepts(stack: ItemStack): Boolean = inputOutput(stack) != null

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
            contents?.getStackInSlot(CRUCIBLE_INPUT)?.let { dropBlockAsItem(world, x, y, z, it) }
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

    @SideOnly(Side.CLIENT) override fun registerBlockIcons(register: IIconRegister) {}

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        side: Int,
        metadata: Int,
    ): IIcon {
        val wood = wood ?: return Blocks.hardened_clay.getIcon(side, 0)
        return wood.log.getIcon(2, wood.logMetadata)
    }
}
