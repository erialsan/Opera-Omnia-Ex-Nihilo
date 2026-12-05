package ooen.industria.rotation

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.IIcon
import net.minecraft.util.MathHelper
import net.minecraft.world.IBlockAccess
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import ooen.fundamentum.Fundamentum

private const val PLACE_FROM_YAW = 2
private const val YAW_PER_QUADRANT = 90.0
private const val AXLE_EDGE = 0.375f
private const val WHEEL_EDGE = 0.375f
private const val AXLES_PER_CRAFT = 4

internal enum class RotaryPart(
    val id: String,
    val material: Material,
    val texture: String,
    val machine: (() -> RotaryMachine)? = null,
) {
    WHEEL("waterwheel", Material.wood, "ooen_industria:waterwheel"),
    AXLE("stone_axle", Material.rock, "stonebrick"),
    GRINDER("rotary_grinder", Material.rock, "furnace_side", ::RotaryGrinder),
    SIFTER("rotary_sifter", Material.wood, "piston_side", ::RotarySifter),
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

    override fun renderAsNormalBlock(): Boolean = !conducts

    override fun getRenderType(): Int = if (part == RotaryPart.WHEEL) -1 else super.getRenderType()

    override fun hasTileEntity(metadata: Int): Boolean = part != RotaryPart.AXLE

    override fun createTileEntity(world: World, metadata: Int): TileEntity? =
        if (part == RotaryPart.WHEEL) RotaryWheel() else part.machine?.invoke()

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
        val axis = MathHelper.floor_double(placer.rotationYaw / YAW_PER_QUADRANT + 0.5) and 1
        world.setBlockMetadataWithNotify(x, y, z, axis, 3)
    }

    override fun setBlockBoundsBasedOnState(world: IBlockAccess, x: Int, y: Int, z: Int) =
        setBoundsFor(RotationAxis.from(world.getBlockMetadata(x, y, z)))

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
            else -> setBlockBounds(0f, 0f, 0f, 1f, 1f, 1f)
        }
    }

    @SideOnly(Side.CLIENT)
    override fun getIcon(side: Int, metadata: Int): IIcon {
        val shaftFace = RotationAxis.from(metadata).connects(ForgeDirection.getOrientation(side))
        return when {
            part == RotaryPart.AXLE && shaftFace -> Blocks.stone.getIcon(1, 0)
            part == RotaryPart.GRINDER && shaftFace -> Blocks.furnace.getIcon(2, 2)
            part == RotaryPart.SIFTER && side == ForgeDirection.UP.ordinal ->
                Blocks.piston.getIcon(1, 1)
            else -> super.getIcon(side, metadata)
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

    override fun breakBlock(world: World, x: Int, y: Int, z: Int, block: Block, metadata: Int) {
        val machine = world.getTileEntity(x, y, z) as? RotaryMachine
        if (!world.isRemote && machine != null) {
            for (slot in 0 until machine.sizeInventory) {
                machine.getStackInSlot(slot)?.let { dropBlockAsItem(world, x, y, z, it) }
            }
        }
        super.breakBlock(world, x, y, z, block, metadata)
    }
}

internal fun registerRotaryMachines(side: Side) {
    val parts =
        RotaryPart.entries.associateWith { part ->
            RotaryBlock(part).also { GameRegistry.registerBlock(it, part.id) }
        }
    val wheel = parts.getValue(RotaryPart.WHEEL)
    val axle = parts.getValue(RotaryPart.AXLE)
    val grinder = parts.getValue(RotaryPart.GRINDER)
    val sifter = parts.getValue(RotaryPart.SIFTER)
    GameRegistry.registerTileEntity(RotaryWheel::class.java, "ooen_industria:waterwheel")
    if (side.isClient) RotaryWheelRenderer.register()
    GameRegistry.registerTileEntity(RotaryGrinder::class.java, "ooen_industria:rotary_grinder")
    GameRegistry.registerTileEntity(RotarySifter::class.java, "ooen_industria:rotary_sifter")
    GameRegistry.addShapedRecipe(
        ItemStack(wheel),
        "P P",
        "PAP",
        "P P",
        'P',
        Blocks.planks,
        'A',
        axle,
    )
    GameRegistry.addShapedRecipe(ItemStack(axle, AXLES_PER_CRAFT), "SSS", 'S', Blocks.stone)
    GameRegistry.addShapedRecipe(
        ItemStack(grinder),
        "SAS",
        "SFS",
        "SHS",
        'S',
        Blocks.stone,
        'A',
        axle,
        'F',
        Blocks.furnace,
        'H',
        Blocks.hopper,
    )
    GameRegistry.addShapedRecipe(
        ItemStack(sifter),
        "PAP",
        "PIP",
        "PHP",
        'P',
        Blocks.planks,
        'A',
        axle,
        'I',
        Items.iron_ingot,
        'H',
        Blocks.hopper,
    )
}
