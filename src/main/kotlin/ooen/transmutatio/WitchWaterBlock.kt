package ooen.transmutatio

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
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
import net.minecraft.item.ItemStack
import net.minecraft.util.IIcon
import net.minecraft.world.World
import net.minecraft.world.WorldServer
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.BlockFluidClassic
import net.minecraftforge.fluids.Fluid
import ooen.core.blockExists
import ooen.core.concreteOreStacks
import ooen.core.getBlock
import ooen.core.getBlockMetadata
import ooen.vessel.BLOOD_FLUID_NAME
import ooen.vessel.placeBucketLiquid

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
            val neighbor = if (world.blockExists(nx, ny, nz)) world.getBlock(nx, ny, nz) else null
            val output =
                neighbor?.let {
                    world.witchWaterMix(it, world.getBlockMetadata(nx, ny, nz) == 0, flowing)
                } ?: continue
            val result = Block.getBlockFromItem(output.item)
            if (neighbor === Blocks.water || neighbor === Blocks.flowing_water) {
                world.replaceFluid(x, y, z, result, output.itemDamage)
            } else {
                world.replaceFluid(nx, ny, nz, result, output.itemDamage)
            }
            return
        }
    }

    private fun World.replaceFluid(
        x: Int,
        y: Int,
        z: Int,
        block: Block,
        metadata: Int,
    ) {
        if (!setBlock(x, y, z, block, metadata, 3)) return
        val pitch =
            MIX_SOUND_PITCH + (rand.nextFloat() - rand.nextFloat()) * MIX_SOUND_PITCH_VARIATION
        playSoundEffect(x + 0.5, y + 0.5, z + 0.5, block.stepSound.breakSound, 0.5f, pitch)
        (this as? WorldServer)?.func_147487_a(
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
        val pos = BlockPos(x, y, z)
        if (pos.y !in 0..<world.height || !world.blockExists(pos)) return false
        val target = world.getBlock(pos)
        return when {
            target === liquid && world.getBlockMetadata(pos) == 0 -> false
            !target.material.isLiquid && !target.isReplaceable(world, pos.x, pos.y, pos.z) -> false
            else -> world.placeBucketLiquid(pos, target, liquid)
        }
    }
}

private const val BLOOD_BLOCK_WEIGHT = 17
private const val RED_SAND = 1
private const val FABRICAE_ROLLS = 99
private const val DIRT_LIMIT = 51
private const val GRASS_LIMIT = 63
private const val COARSE_DIRT_LIMIT = 75
private const val MYCELIUM_LIMIT = 87
private val FABRICAE_ROCK_ORES = listOf("stoneAndesite", "stoneDiorite", "stoneGranite")

private fun World.fabricaeSoil(): ItemStack =
    when (rand.nextInt(FABRICAE_ROLLS)) {
        in 0..<DIRT_LIMIT -> ItemStack(Blocks.dirt)
        in DIRT_LIMIT..<GRASS_LIMIT -> ItemStack(Blocks.grass)
        in GRASS_LIMIT..<COARSE_DIRT_LIMIT -> ItemStack(Blocks.dirt, 1, 1)
        in COARSE_DIRT_LIMIT..<MYCELIUM_LIMIT -> ItemStack(Blocks.mycelium)
        else -> ItemStack(Blocks.dirt, 1, 2)
    }

private fun World.fabricaeRock(): ItemStack {
    val roll = rand.nextInt(FABRICAE_ROCK_ORES.size * 2)
    val ore = FABRICAE_ROCK_ORES.getOrNull(roll)
    return ore?.let { concreteOreStacks(it).firstOrNull() } ?: ItemStack(Blocks.cobblestone)
}

private fun World.witchWaterMix(
    neighbor: Block,
    source: Boolean,
    flowing: Boolean,
): ItemStack? =
    when (neighbor) {
        Blocks.water,
        Blocks.flowing_water -> {
            if (!flowing) {
                null
            } else if (Transmutatio.fabricaeFluidGenerators) {
                fabricaeSoil()
            } else {
                ItemStack(Blocks.dirt, 1, rand.nextInt(3))
            }
        }

        Blocks.lava,
        Blocks.flowing_lava -> {
            when {
                Transmutatio.fabricaeFluidGenerators -> fabricaeRock()
                source -> ItemStack(Blocks.obsidian)
                else -> ItemStack(Blocks.netherrack)
            }
        }

        else -> {
            if ((neighbor as? FabricaeFluidBlock)?.fluidType?.name == BLOOD_FLUID_NAME) {
                if (rand.nextInt(BLOOD_BLOCK_WEIGHT) == 0) {
                    ItemStack(Blocks.netherrack)
                } else {
                    ItemStack(Blocks.sand, 1, RED_SAND)
                }
            } else {
                null
            }
        }
    }
