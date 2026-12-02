package ooen.transmutatio

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.entity.Entity
import net.minecraft.entity.EntityLivingBase
import net.minecraft.init.Blocks
import net.minecraft.item.ItemBucket
import net.minecraft.util.IIcon
import net.minecraft.world.World
import net.minecraft.world.WorldServer
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.BlockFluidClassic
import net.minecraftforge.fluids.Fluid

private const val WITCH_WATER_HARDNESS = 100f
private const val MIX_SOUND_PITCH = 2.6f
private const val MIX_SOUND_PITCH_VARIATION = 0.8f
private const val MIX_SMOKE_PARTICLES = 10
private const val LAVA_MIX_VARIANTS = 4

internal class WitchWaterBlock(private val liquid: Fluid) :
    BlockFluidClassic(liquid, Material.water) {
    private lateinit var flowingIcon: IIcon

    init {
        setBlockName("ooen.witch_water")
        setHardness(WITCH_WATER_HARDNESS)
        setLightOpacity(3)
    }

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) {
        blockIcon = register.registerIcon("ooen_transmutatio:witch_water_still")
        flowingIcon = register.registerIcon("ooen_transmutatio:witch_water_flow")
        liquid.setIcons(blockIcon, flowingIcon)
    }

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        side: Int,
        metadata: Int,
    ): IIcon = if (side < 2) blockIcon else flowingIcon

    override fun onBlockAdded(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ) {
        super.onBlockAdded(world, x, y, z)
        mixWithAdjacentFluid(world, x, y, z)
    }

    override fun onNeighborBlockChange(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        neighbor: Block,
    ) {
        super.onNeighborBlockChange(world, x, y, z, neighbor)
        mixWithAdjacentFluid(world, x, y, z)
    }

    private fun mixWithAdjacentFluid(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ) {
        if (world.isRemote || world.getBlock(x, y, z) !== this) return
        for (side in ForgeDirection.VALID_DIRECTIONS) {
            if (side == ForgeDirection.DOWN) continue
            val nx = x + side.offsetX
            val ny = y + side.offsetY
            val nz = z + side.offsetZ
            if (!world.blockExists(nx, ny, nz)) continue
            val neighbor = world.getBlock(nx, ny, nz)
            val result =
                when (neighbor) {
                    Blocks.water,
                    Blocks.flowing_water -> Blocks.dirt to world.rand.nextInt(3)

                    Blocks.lava,
                    Blocks.flowing_lava -> lavaMixResult(world)

                    else -> continue
                }
            if (world.setBlock(x, y, z, result.first, result.second, 3)) {
                val pitch =
                    MIX_SOUND_PITCH +
                        (world.rand.nextFloat() - world.rand.nextFloat()) *
                            MIX_SOUND_PITCH_VARIATION
                world.playSoundEffect(
                    x + 0.5,
                    y + 0.5,
                    z + 0.5,
                    result.first.stepSound.breakSound,
                    0.5f,
                    pitch,
                )
                (world as? WorldServer)?.func_147487_a(
                    "largesmoke",
                    x + 0.5,
                    y + 0.5,
                    z + 0.5,
                    MIX_SMOKE_PARTICLES,
                    0.5,
                    0.5,
                    0.5,
                    0.0,
                )
            }
            return
        }
    }

    private fun lavaMixResult(world: World): Pair<Block, Int> {
        val stone = GameRegistry.findBlock("etfuturum", "stone") ?: return Blocks.cobblestone to 0
        return when (val variant = world.rand.nextInt(LAVA_MIX_VARIANTS)) {
            0 -> Blocks.cobblestone to 0
            else -> stone to (2 * variant - 1)
        }
    }

    override fun onEntityCollidedWithBlock(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        entity: Entity,
    ) {
        if (world.isRemote || entity !is EntityLivingBase || !entity.isEntityAlive) return
        if (
            entity.boundingBox.minY >= y + getFilledPercentage(world, x, y, z) &&
                world.getBlock(x, y + 1, z) !== this
        ) {
            return
        }
        WitchWaterContact.apply(world, entity)
    }
}

internal class WitchWaterBucket(private val liquid: WitchWaterBlock) : ItemBucket(liquid) {
    @SideOnly(Side.CLIENT)
    override fun registerIcons(register: IIconRegister) {
        itemIcon = registerWitchWaterBucketIcon(register, iconString)
    }

    override fun tryPlaceContainedLiquid(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): Boolean {
        if (y !in 0 until world.height || !world.blockExists(x, y, z)) return false
        val target = world.getBlock(x, y, z)
        if (target === liquid && world.getBlockMetadata(x, y, z) == 0) return false
        if (!target.material.isLiquid && !target.isReplaceable(world, x, y, z)) return false
        if (!world.isRemote && !target.material.isLiquid && !world.isAirBlock(x, y, z)) {
            world.func_147480_a(x, y, z, true)
        }
        return world.setBlock(x, y, z, liquid, 0, 3)
    }
}
