package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.IIcon
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.oredict.OreDictionary
import ooen.exchangeBucket

internal const val COMPOST_CAPACITY = 8
internal const val COMPOST_TICKS = 200
internal const val COMPOST_READY = COMPOST_CAPACITY + 1
internal const val BARREL_WATER = 10
internal const val BARREL_LAVA = 11
private const val BARREL_CLAY = 12
private const val BARREL_QUARTZ = 13
private const val BARREL_END_STONE = 14
private const val BARREL_SOUL_SAND = 15
// Render states beyond the legacy metadata range.
internal const val BARREL_WITCH_WATER = 16
internal const val BARREL_EXTRA_FLUID = 17
internal const val BARREL_EXTRA_PRODUCT = 18

internal class ExtraBarrelReaction(
    val liquid: Int,
    val ingredient: ItemStack,
    val output: ItemStack,
)

internal val extraBarrelReactions = mutableListOf<ExtraBarrelReaction>()

internal enum class BarrelReaction(
    val liquid: Int,
    val result: Int,
    val ingredient: () -> ItemStack?,
    val output: () -> ItemStack,
) {
    CLAY(
        BARREL_WATER,
        BARREL_CLAY,
        { GameRegistry.findItem("ooen_malleus", "dust")?.let(::ItemStack) },
        { ItemStack(Blocks.clay) },
    ),
    QUARTZ(BARREL_LAVA, BARREL_QUARTZ, { ItemStack(Items.redstone) }, { ItemStack(Items.quartz) }),
    END_STONE(
        BARREL_LAVA,
        BARREL_END_STONE,
        { ItemStack(Items.glowstone_dust) },
        { ItemStack(Blocks.end_stone) },
    ),
    SOUL_SAND(
        BARREL_WITCH_WATER,
        BARREL_SOUL_SAND,
        { ItemStack(Blocks.sand, 1, OreDictionary.WILDCARD_VALUE) },
        { ItemStack(Blocks.soul_sand) },
    ),
}

internal fun barrelBucket(liquid: Int): Item? =
    when (liquid) {
        BARREL_WATER -> Items.water_bucket
        BARREL_LAVA -> Items.lava_bucket
        BARREL_WITCH_WATER -> GameRegistry.findItem("ooen_transmutatio", "witch_water_bucket")
        else -> null
    }

internal fun barrelLiquid(name: String): Int =
    when (name) {
        "water" -> BARREL_WATER
        "lava" -> BARREL_LAVA
        WITCH_WATER_NAME -> BARREL_WITCH_WATER
        else -> BARREL_EXTRA_FLUID
    }

internal class CompostBarrel(private val wood: VanillaWood?) :
    Block(if (wood == null) Material.rock else Material.wood) {
    val isStone = wood == null

    init {
        setBlockName("ooen.barrel${wood?.suffix ?: "_stone"}")
        if (wood == null) {
            setHardness(2f)
            setStepSound(soundTypeStone)
            setHarvestLevel("pickaxe", 0)
        } else {
            setHardness(1.5f)
            setStepSound(soundTypeWood)
        }
    }

    override fun isOpaqueCube(): Boolean = false

    override fun renderAsNormalBlock(): Boolean = false

    override fun getRenderType(): Int = Fundamentum.barrelRenderType

    override fun hasTileEntity(metadata: Int): Boolean = true

    override fun createTileEntity(world: World, metadata: Int): TileEntity = BarrelContents()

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
        val contents = world.getTileEntity(x, y, z) as? BarrelContents ?: return false
        val held = player.currentEquippedItem
        if (held == null) {
            val slot = if (player.isSneaking) BARREL_INPUT else BARREL_OUTPUT
            if (contents.getStackInSlot(slot) == null) return false
            if (!world.isRemote) {
                contents.decrStackSize(slot, contents.inventoryStackLimit)?.let {
                    dropBlockAsItem(world, x, y, z, it)
                }
            }
            return true
        }
        if (held.stackSize <= 0) return false
        val direction = ForgeDirection.getOrientation(side)
        val filled = FluidContainerRegistry.getFluidForFilledItem(held)
        val empty = FluidContainerRegistry.drainFluidContainer(held)
        if (filled?.amount == BUCKET_VOLUME && empty?.item == Items.bucket) {
            if (contents.fill(direction, filled, false) == filled.amount && !world.isRemote) {
                contents.fill(direction, filled, true)
                if (!player.capabilities.isCreativeMode) player.exchangeBucket(held, empty)
            }
            return true
        }
        if (held.item == Items.bucket) {
            val fluid = contents.drain(direction, BUCKET_VOLUME, false) ?: return true
            if (fluid.amount != BUCKET_VOLUME) return true
            val bucket = FluidContainerRegistry.fillFluidContainer(fluid, held) ?: return true
            if (!world.isRemote) {
                contents.drain(direction, fluid, true)
                player.exchangeBucket(held, bucket)
            }
            return true
        }
        if (!contents.accepts(held)) return false
        if (!world.isRemote && contents.process(held) && !player.capabilities.isCreativeMode) {
            held.stackSize--
        }
        return true
    }

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) =
        BarrelRenderer.registerIcons(register)

    @SideOnly(Side.CLIENT)
    override fun getIcon(side: Int, metadata: Int): IIcon =
        wood?.let { Blocks.planks.getIcon(side, it.metadata) } ?: Blocks.stone.getIcon(side, 0)

    override fun breakBlock(world: World, x: Int, y: Int, z: Int, block: Block, metadata: Int) {
        if (!world.isRemote) {
            val contents = world.getTileEntity(x, y, z) as? BarrelContents
            if (contents == null) {
                barrelProduct(metadata)?.let { dropBlockAsItem(world, x, y, z, it) }
            } else {
                contents.initialize(metadata)
                for (slot in 0 until contents.sizeInventory) {
                    contents.getStackInSlot(slot)?.let { dropBlockAsItem(world, x, y, z, it) }
                }
            }
        }
        super.breakBlock(world, x, y, z, block, metadata)
    }
}

internal fun barrelProduct(fill: Int): ItemStack? =
    when (fill) {
        COMPOST_READY -> ItemStack(Blocks.dirt)
        else -> BarrelReaction.entries.firstOrNull { it.result == fill }?.output?.invoke()
    }

internal fun barrelSurfaceBlock(fill: Int): Block? =
    when (fill) {
        COMPOST_READY -> Blocks.dirt
        BARREL_WATER -> Blocks.water
        BARREL_LAVA -> Blocks.lava
        BARREL_CLAY -> Blocks.clay
        BARREL_QUARTZ -> Blocks.quartz_block
        BARREL_END_STONE -> Blocks.end_stone
        BARREL_SOUL_SAND -> Blocks.soul_sand
        else -> null
    }
