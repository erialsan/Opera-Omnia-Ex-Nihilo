package ooen.fundamentum

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.util.Random
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.ChatComponentTranslation
import net.minecraft.util.IIcon
import net.minecraft.util.StatCollector
import net.minecraft.world.EnumDifficulty
import net.minecraft.world.IBlockAccess
import net.minecraft.world.World
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidStack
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
// Synthetic fill states are stored in the tile entity under the water or lava metadata.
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

internal fun barrelContents(world: IBlockAccess, x: Int, y: Int, z: Int, metadata: Int): Int {
    if (metadata != BARREL_WATER && metadata != BARREL_LAVA) return metadata
    val contents = world.getTileEntity(x, y, z) as? BarrelContents ?: return metadata
    if (contents.product != null) return BARREL_EXTRA_PRODUCT
    if (metadata == BARREL_LAVA) return metadata
    return when {
        contents.hasExtraFluid -> BARREL_EXTRA_FLUID
        contents.isWitchWater -> BARREL_WITCH_WATER
        else -> metadata
    }
}

internal class CompostBarrel(private val wood: VanillaWood?) :
    Block(if (wood == null) Material.rock else Material.wood) {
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

    override fun hasTileEntity(metadata: Int): Boolean =
        metadata == BARREL_WATER || metadata == BARREL_LAVA

    override fun createTileEntity(world: World, metadata: Int): TileEntity? =
        if (hasTileEntity(metadata)) BarrelContents() else null

    override fun onNeighborBlockChange(world: World, x: Int, y: Int, z: Int, block: Block) {
        if (!world.isRemote && world.getBlockMetadata(x, y, z) == BARREL_WATER) {
            // Instantiate contents when an older, already-filled barrel gains a neighbor.
            world.getTileEntity(x, y, z)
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
        val fill = barrelContents(world, x, y, z, world.getBlockMetadata(x, y, z))
        val contents = world.getTileEntity(x, y, z) as? BarrelContents
        val held = player.currentEquippedItem
        contents?.summonSeconds?.let { seconds ->
            if (!world.isRemote && held == null) {
                player.addChatComponentMessage(
                    ChatComponentTranslation("ooen.barrel.summoning", seconds)
                )
            }
            return true
        }
        if (held == null) {
            val product = barrelProduct(fill, contents) ?: return false
            if (!world.isRemote && world.setBlockMetadataWithNotify(x, y, z, 0, 3)) {
                if (fill == BARREL_EXTRA_PRODUCT) world.removeTileEntity(x, y, z)
                dropBlockAsItem(world, x, y, z, product)
            }
            return true
        }
        if (held.stackSize <= 0) return false
        val doll = held.item as? SummoningDoll
        if (doll != null) {
            val fluidName =
                when (fill) {
                    BARREL_LAVA -> "lava"
                    BARREL_WITCH_WATER -> WITCH_WATER_NAME
                    BARREL_EXTRA_FLUID -> contents?.extraFluid?.name
                    else -> null
                }
            if (fluidName != doll.fluidName || contents == null) return false
            if (!world.isRemote) {
                if (world.difficultySetting == EnumDifficulty.PEACEFUL) {
                    player.addChatComponentMessage(ChatComponentTranslation("ooen.barrel.peaceful"))
                } else {
                    contents.startSummon(held)
                    if (!player.capabilities.isCreativeMode) held.stackSize--
                }
            }
            return true
        }
        if (fill == 0 && wood == null && extraSummoningFluids.isNotEmpty()) {
            val extra = FluidContainerRegistry.getFluidForFilledItem(held)
            val fluid = extra?.getFluid()
            val empty = FluidContainerRegistry.drainFluidContainer(held)
            if (
                extra?.amount == BUCKET_VOLUME &&
                    fluid != null &&
                    fluid.name in extraSummoningFluids &&
                    empty?.item == Items.bucket
            ) {
                if (!world.isRemote && world.setBlockMetadataWithNotify(x, y, z, BARREL_WATER, 3)) {
                    (world.getTileEntity(x, y, z) as BarrelContents).fillExtraFluid(fluid)
                    if (!player.capabilities.isCreativeMode) player.exchangeBucket(held, empty)
                }
                return true
            }
        }
        if (fill == BARREL_EXTRA_FLUID && held.item == Items.bucket) {
            val fluid = contents?.extraFluid ?: return false
            val bucket =
                FluidContainerRegistry.fillFluidContainer(FluidStack(fluid, BUCKET_VOLUME), held)
                    ?: return false
            if (!world.isRemote && world.setBlockMetadataWithNotify(x, y, z, 0, 3)) {
                world.removeTileEntity(x, y, z)
                player.exchangeBucket(held, bucket)
            }
            return true
        }
        val liquid =
            when (held.item) {
                Items.water_bucket -> BARREL_WATER
                Items.lava_bucket -> BARREL_LAVA
                barrelBucket(BARREL_WITCH_WATER) -> BARREL_WITCH_WATER
                else -> null
            }
        if (liquid != null) {
            val metadata = if (liquid == BARREL_WITCH_WATER) BARREL_WATER else liquid
            if (
                fill == 0 &&
                    (liquid != BARREL_LAVA || wood == null) &&
                    !world.isRemote &&
                    world.setBlockMetadataWithNotify(x, y, z, metadata, 3)
            ) {
                if (liquid == BARREL_WITCH_WATER) {
                    (world.getTileEntity(x, y, z) as BarrelContents).makeWitchWater()
                }
                if (!player.capabilities.isCreativeMode) player.exchangeBucket(held, Items.bucket)
            }
            return true
        }
        val filledBucket = barrelBucket(fill)
        if (held.item == Items.bucket && filledBucket != null) {
            if (!world.isRemote && world.setBlockMetadataWithNotify(x, y, z, 0, 3)) {
                world.removeTileEntity(x, y, z)
                player.exchangeBucket(held, filledBucket)
            }
            return true
        }
        val mixed =
            BarrelReaction.entries.firstOrNull { reaction ->
                reaction.liquid == fill &&
                    reaction.ingredient()?.let { OreDictionary.itemMatches(it, held, false) } ==
                        true
            }
        if (mixed != null) {
            if (!world.isRemote && world.setBlockMetadataWithNotify(x, y, z, mixed.result, 3)) {
                world.removeTileEntity(x, y, z)
                if (!player.capabilities.isCreativeMode) held.stackSize--
            }
            return true
        }
        if (contents != null) {
            val product =
                extraBarrelReactions
                    .firstOrNull { it.liquid == fill && it.ingredient.isItemEqual(held) }
                    ?.output
            if (product != null) {
                if (!world.isRemote) {
                    contents.storeProduct(product)
                    if (!player.capabilities.isCreativeMode) held.stackSize--
                }
                return true
            }
        }
        if (fill >= COMPOST_CAPACITY || !PlantInputs.accepts(held)) return false
        if (!world.isRemote && world.setBlockMetadataWithNotify(x, y, z, fill + 1, 3)) {
            if (!player.capabilities.isCreativeMode) held.stackSize--
            if (fill + 1 == COMPOST_CAPACITY)
                world.scheduleBlockUpdate(x, y, z, this, COMPOST_TICKS)
        }
        return true
    }

    override fun updateTick(world: World, x: Int, y: Int, z: Int, random: Random) {
        if (world.getBlockMetadata(x, y, z) == COMPOST_CAPACITY) {
            world.setBlockMetadataWithNotify(x, y, z, COMPOST_READY, 3)
        }
    }

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) =
        BarrelRenderer.registerIcons(register)

    @SideOnly(Side.CLIENT)
    override fun getIcon(side: Int, metadata: Int): IIcon =
        wood?.let { Blocks.planks.getIcon(side, it.metadata) } ?: Blocks.stone.getIcon(side, 0)

    override fun getDrops(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        metadata: Int,
        fortune: Int,
    ): ArrayList<ItemStack> =
        super.getDrops(world, x, y, z, metadata, fortune).apply {
            if (metadata > COMPOST_READY) {
                val fill = barrelContents(world, x, y, z, metadata)
                val contents = world.getTileEntity(x, y, z) as? BarrelContents
                barrelProduct(fill, contents)?.let(::add)
            }
        }

    override fun removedByPlayer(
        world: World,
        player: EntityPlayer,
        x: Int,
        y: Int,
        z: Int,
        willHarvest: Boolean,
    ): Boolean {
        // Keep the stored product accessible to getDrops during a survival harvest.
        if (willHarvest && (world.getTileEntity(x, y, z) as? BarrelContents)?.product != null)
            return true
        return super.removedByPlayer(world, player, x, y, z, willHarvest)
    }

    override fun harvestBlock(
        world: World,
        player: EntityPlayer,
        x: Int,
        y: Int,
        z: Int,
        metadata: Int,
    ) {
        val storedProduct = (world.getTileEntity(x, y, z) as? BarrelContents)?.product
        super.harvestBlock(world, player, x, y, z, metadata)
        if (storedProduct != null && world.getBlock(x, y, z) == this) world.setBlockToAir(x, y, z)
    }

    fun contentsStatus(fill: Int, contents: BarrelContents?): String {
        contents?.summonSeconds?.let {
            return StatCollector.translateToLocalFormatted("ooen.barrel.summoning", it)
        }
        return when (fill) {
            COMPOST_READY -> StatCollector.translateToLocal("ooen.barrel.ready")
            COMPOST_CAPACITY -> StatCollector.translateToLocal("ooen.barrel.working")
            BARREL_WATER -> liquidStatus(Blocks.water.localizedName)
            BARREL_LAVA -> liquidStatus(Blocks.lava.localizedName)
            BARREL_WITCH_WATER -> liquidStatus(StatCollector.translateToLocal("ooen.witch_water"))
            BARREL_EXTRA_FLUID ->
                contents?.extraFluid?.let {
                    liquidStatus(it.getLocalizedName(FluidStack(it, BUCKET_VOLUME)))
                } ?: StatCollector.translateToLocal("ooen.barrel.unknown_fluid")
            else ->
                barrelProduct(fill, contents)?.displayName
                    ?: StatCollector.translateToLocalFormatted(
                        "ooen.barrel.fill",
                        fill,
                        COMPOST_CAPACITY,
                    )
        }
    }

    private fun liquidStatus(name: String): String =
        StatCollector.translateToLocalFormatted("ooen.barrel.liquid", name, 1000)
}

internal fun barrelProduct(fill: Int, contents: BarrelContents? = null): ItemStack? =
    when (fill) {
        COMPOST_READY -> ItemStack(Blocks.dirt)
        BARREL_EXTRA_PRODUCT -> contents?.product?.copy()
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
