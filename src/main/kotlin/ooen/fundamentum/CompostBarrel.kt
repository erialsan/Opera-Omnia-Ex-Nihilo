package ooen.fundamentum

import com.gtnewhorizon.gtnhlib.api.IBlockWithOutlineShape
import com.gtnewhorizon.gtnhlib.api.OutlineShape
import com.gtnewhorizon.gtnhlib.util.data.ImmutableBlockMeta
import com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatUtil
import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.creativetab.CreativeTabs
import net.minecraft.enchantment.Enchantment
import net.minecraft.entity.Entity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.IIcon
import net.minecraft.world.EnumDifficulty
import net.minecraft.world.World
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidStack
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.VanillaWood
import ooen.vessel.*

internal val COMPOST_CAPACITY: Int
    get() = FundamentumConfig.barrel.compostCapacity

internal val COMPOST_TICKS: Int
    get() = FundamentumConfig.barrel.compostTicks
private const val WOOD_BARREL_HARDNESS = 1.5f
private const val GLASS_BARREL_HARDNESS = 0.7f
private const val BARREL_OUTER_MIN = 2.0 / 16
private const val BARREL_OUTER_MAX = 14.0 / 16
internal const val BARREL_INNER_MIN = 3.0 / 16
internal const val BARREL_INNER_MAX = 13.0 / 16
// Keep visual outer bounds [2/16..14/16] while giving a 0.6-wide player room to step inside.
private const val BARREL_COLLISION_INNER_MIN = 2.25 / 16
private const val BARREL_COLLISION_INNER_MAX = 13.75 / 16
internal const val BARREL_FLOOR_TOP = 2.0 / 16

private fun barrelShell(
    innerMin: Double,
    innerMax: Double,
): List<AxisAlignedBB> =
    listOf(
        AxisAlignedBB.getBoundingBox(
            BARREL_OUTER_MIN,
            0.0,
            BARREL_OUTER_MIN,
            BARREL_OUTER_MAX,
            BARREL_FLOOR_TOP,
            BARREL_OUTER_MAX,
        ),
        AxisAlignedBB.getBoundingBox(
            BARREL_OUTER_MIN,
            BARREL_FLOOR_TOP,
            BARREL_OUTER_MIN,
            BARREL_OUTER_MAX,
            1.0,
            innerMin,
        ),
        AxisAlignedBB.getBoundingBox(
            BARREL_OUTER_MIN,
            BARREL_FLOOR_TOP,
            innerMax,
            BARREL_OUTER_MAX,
            1.0,
            BARREL_OUTER_MAX,
        ),
        AxisAlignedBB.getBoundingBox(
            BARREL_OUTER_MIN,
            BARREL_FLOOR_TOP,
            innerMin,
            innerMin,
            1.0,
            innerMax,
        ),
        AxisAlignedBB.getBoundingBox(
            innerMax,
            BARREL_FLOOR_TOP,
            innerMin,
            BARREL_OUTER_MAX,
            1.0,
            innerMax,
        ),
    )

internal val BARREL_PARTS: List<AxisAlignedBB> = barrelShell(BARREL_INNER_MIN, BARREL_INNER_MAX)

private val BARREL_COLLISION_PARTS: List<AxisAlignedBB> =
    barrelShell(BARREL_COLLISION_INNER_MIN, BARREL_COLLISION_INNER_MAX)

private val BARREL_OUTLINE: OutlineShape = OutlineShape.of(BARREL_PARTS)

internal enum class BarrelMaterial(val blockMaterial: Material) {
    WOOD(Material.wood),
    STONE(Material.rock),
    GLASS(Material.glass),
}

internal open class CompostBarrel(
    private val wood: VanillaWood?,
    id: String = "barrel${wood?.suffix ?: "_stone"}",
    private val surface: ImmutableBlockMeta? = null,
    private val kind: BarrelMaterial =
        if (wood == null) BarrelMaterial.STONE else BarrelMaterial.WOOD,
    private val hasJsonModel: Boolean = true,
) : EnchantableVesselBlock(kind.blockMaterial), InspectableBlock, IBlockWithOutlineShape {
    val acceptsHotFluids: Boolean
        get() = kind != BarrelMaterial.WOOD

    val canSeep: Boolean
        get() = kind == BarrelMaterial.WOOD

    override val coloredItem: Boolean
        get() = surface?.block === Blocks.stained_glass

    override val vesselEnchantments = listOf(Enchantment.efficiency, Enchantment.thorns)

    init {
        setBlockName("ooen.$id")
        setBlockBounds(
            BARREL_OUTER_MIN.toFloat(),
            0f,
            BARREL_OUTER_MIN.toFloat(),
            BARREL_OUTER_MAX.toFloat(),
            1f,
            BARREL_OUTER_MAX.toFloat(),
        )
        when (kind) {
            BarrelMaterial.WOOD -> {
                setHardness(WOOD_BARREL_HARDNESS).setStepSound(soundTypeWood)
            }

            BarrelMaterial.STONE -> {
                setHardness(2f).setStepSound(soundTypeStone)
                setHarvestLevel("pickaxe", 0)
            }

            BarrelMaterial.GLASS -> {
                setHardness(GLASS_BARREL_HARDNESS).setStepSound(soundTypeGlass)
            }
        }
    }

    override fun isOpaqueCube(): Boolean = false

    override fun renderAsNormalBlock(): Boolean = false

    override fun getRenderType(): Int = if (hasJsonModel) 0 else Fundamentum.barrelRenderType

    override fun getOutlineShape(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): OutlineShape = BARREL_OUTLINE

    override fun addCollisionBoxesToList(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        mask: AxisAlignedBB,
        list: MutableList<AxisAlignedBB>,
        collidingEntity: Entity?,
    ) {
        for (part in BARREL_COLLISION_PARTS) {
            val box = part.getOffsetBoundingBox(x.toDouble(), y.toDouble(), z.toDouble())
            if (mask.intersectsWith(box)) list.add(box)
        }
    }

    @SideOnly(Side.CLIENT)
    override fun getRenderBlockPass(): Int = if (kind == BarrelMaterial.GLASS) 1 else 0

    override fun hasTileEntity(metadata: Int): Boolean = true

    override fun createTileEntity(
        world: World,
        metadata: Int,
    ): TileEntity = BarrelContents()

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
        return if (held == null) {
            val slot = if (player.isSneaking) BARREL_INPUT else BARREL_OUTPUT
            contents.collectSlot(slot, player)
        } else {
            contents.useProcessingInput(player, held, side, contents::accepts) { stack ->
                val wasWitchWater = contents.liquid?.getFluid()?.name == WITCH_WATER_NAME
                val processed = contents.process(stack)
                if (processed) {
                    if (stack.item is SummoningDoll) {
                        OoenAchievements.grant(player, OoenAchievement.SUMMONING_DOLL)
                    } else if (wasWitchWater) {
                        OoenAchievements.grant(player, OoenAchievement.WITCH_WATER_TRANSFORM)
                    }
                    if (contents.product?.isBarrelSlimeOutput() == true) {
                        OoenAchievements.grant(player, OoenAchievement.SLIME_BARREL)
                    }
                }
                processed
            }
        }
    }

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) =
        BarrelRenderer.registerIcons(register)

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        side: Int,
        metadata: Int,
    ): IIcon =
        surface?.let { it.block.getIcon(side, if (coloredItem) metadata else it.blockMeta) }
            ?: wood?.let { Blocks.planks.getIcon(side, it.metadata) }
            ?: Blocks.stone.getIcon(side, 0)

    @SideOnly(Side.CLIENT)
    override fun getSubBlocks(
        item: Item,
        tab: CreativeTabs?,
        stacks: MutableList<ItemStack>,
    ) {
        if (coloredItem) {
            Blocks.stained_glass.getSubBlocks(item, tab, stacks)
        } else {
            super.getSubBlocks(item, tab, stacks)
        }
    }

    override fun damageDropped(metadata: Int): Int = if (coloredItem) metadata else 0

    override fun writeInspectionData(
        context: BlockInspectionContext,
        tag: NBTTagCompound,
    ) {
        val contents = context.tile as? BarrelContents ?: return
        writeBufferedInput(tag, contents.getStackInSlot(BARREL_INPUT))
    }

    override fun appendInspectionTooltip(
        context: BlockInspectionContext,
        tooltip: MutableList<String>,
    ) {
        val contents = context.tile as? BarrelContents ?: return
        when (val state = contents.state) {
            is BarrelState.Summoning -> {
                if (context.world.difficultySetting != EnumDifficulty.PEACEFUL) {
                    tooltip.add(inspectionText("ooen.barrel.summoning", state.remainingSeconds))
                } else {
                    appendBarrelLiquidTooltip(context.world, tooltip, state.fluid)
                }
            }

            is BarrelState.Brewing -> {
                tooltip.add(inspectionText("ooen.barrel.brewing", state.progress))
            }

            is BarrelState.Solid -> {
                tooltip.add(inspectionText("ooen.tooltip.output", state.product.displayName))
            }

            is BarrelState.Liquid -> {
                appendBarrelLiquidTooltip(context.world, tooltip, state.fluid)
            }

            is BarrelState.Curdling -> {
                appendBarrelLiquidTooltip(context.world, tooltip, state.fluid)
            }

            is BarrelState.Composting -> {
                if (state.fill >= COMPOST_CAPACITY) {
                    tooltip.add(inspectionText("ooen.barrel.working"))
                } else {
                    tooltip.add(inspectionText("ooen.barrel.fill", state.fill, COMPOST_CAPACITY))
                }
            }

            BarrelState.Empty -> {
                tooltip.add(inspectionText("ooen.barrel.fill", 0, COMPOST_CAPACITY))
            }
        }
        appendBufferedInput(context.nbt, tooltip)
    }
}

private fun appendBarrelLiquidTooltip(
    world: World,
    tooltip: MutableList<String>,
    liquid: FluidStack,
) {
    val fluidName = liquid.getFluid().name
    val name =
        if (fluidName == WITCH_WATER_NAME) {
            inspectionText("ooen.witch_water")
        } else {
            liquid.localizedName
        }
    tooltip.add(
        inspectionText("ooen.barrel.liquid", name, NumberFormatUtil.formatFluid(liquid.amount))
    )
    val summonsMob = fluidName in extraSummoningFluids
    if (
        liquid.amount == BUCKET_VOLUME &&
            world.difficultySetting == EnumDifficulty.PEACEFUL &&
            summonsMob
    ) {
        tooltip.add(inspectionText("ooen.barrel.peaceful"))
    }
}

internal fun ItemStack.isBarrelSlimeOutput(): Boolean =
    item === Items.slime_ball || item === GameRegistry.findItem("etfuturum", "slime")
