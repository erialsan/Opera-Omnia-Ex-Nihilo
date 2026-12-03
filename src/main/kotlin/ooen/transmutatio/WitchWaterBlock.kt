package ooen.transmutatio

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.MapColor
import net.minecraft.block.material.MaterialLiquid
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

// Vanilla fluids must leave witch water in place until the custom reaction runs.
private val witchWaterMaterial =
    object : MaterialLiquid(MapColor.waterColor) {
        override fun blocksMovement(): Boolean = true
    }

internal class WitchWaterBlock(private val liquid: Fluid) :
    BlockFluidClassic(liquid, witchWaterMaterial) {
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
        val flowing = world.getBlockMetadata(x, y, z) != 0
        for (side in ForgeDirection.VALID_DIRECTIONS) {
            val nx = x + side.offsetX
            val ny = y + side.offsetY
            val nz = z + side.offsetZ
            if (!world.blockExists(nx, ny, nz)) continue
            val neighbor = world.getBlock(nx, ny, nz)
            when (neighbor) {
                Blocks.water,
                Blocks.flowing_water ->
                    if (flowing) {
                        replaceFluid(world, x, y, z, Blocks.dirt, world.rand.nextInt(3))
                        return
                    }

                Blocks.lava,
                Blocks.flowing_lava -> {
                    val result =
                        if (world.getBlockMetadata(nx, ny, nz) == 0) Blocks.obsidian
                        else Blocks.netherrack
                    replaceFluid(world, nx, ny, nz, result, 0)
                    return
                }
            }
        }
    }

    private fun replaceFluid(world: World, x: Int, y: Int, z: Int, block: Block, metadata: Int) {
        if (!world.setBlock(x, y, z, block, metadata, 3)) return
        val pitch =
            MIX_SOUND_PITCH +
                (world.rand.nextFloat() - world.rand.nextFloat()) * MIX_SOUND_PITCH_VARIATION
        world.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, block.stepSound.breakSound, 0.5f, pitch)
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
