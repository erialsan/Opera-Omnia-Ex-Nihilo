package ooen.cribrum

import com.gtnewhorizon.gtnhlib.api.IBlockWithOutlineShape
import com.gtnewhorizon.gtnhlib.api.OutlineShape
import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.entity.Entity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.IIcon
import net.minecraft.world.World
import net.minecraftforge.common.FishingHooks
import ooen.client.OpenBlockRenderer
import ooen.client.OpenBlockRenderer.Surface
import ooen.core.VanillaWood
import ooen.core.blockPos
import ooen.fundamentum.Fundamentum
import ooen.vessel.BlockInspectionContext
import ooen.vessel.InspectableBlock
import ooen.vessel.ProcessingInventory
import ooen.vessel.inspectionText

private val MIN_CATCH_SECONDS: Int
    get() = CribrumConfig.strainer.minCatchSeconds
private val MAX_CATCH_SECONDS: Int
    get() = CribrumConfig.strainer.maxCatchSeconds.coerceAtLeast(MIN_CATCH_SECONDS)
private const val CATCH_SLOTS = 8
private const val FISH_WEIGHT = 85
private const val JUNK_WEIGHT = 10
private const val STRAINER_HARDNESS = 1.5f
private const val STRAINER_POST_WIDTH = 2.0 / 16
private const val STRAINER_FAR_POST = 1.0 - STRAINER_POST_WIDTH
private const val STRAINER_BASKET_BOTTOM = 3.0 / 16
private const val STRAINER_BASKET_FLOOR_MIN = 2.0 / 16
private const val STRAINER_BASKET_TOP = 14.0 / 16

private val STRAINER_FRAME: List<AxisAlignedBB> =
    listOf(
        AxisAlignedBB.getBoundingBox(0.0, 0.0, 0.0, STRAINER_POST_WIDTH, 1.0, STRAINER_POST_WIDTH),
        AxisAlignedBB.getBoundingBox(STRAINER_FAR_POST, 0.0, 0.0, 1.0, 1.0, STRAINER_POST_WIDTH),
        AxisAlignedBB.getBoundingBox(0.0, 0.0, STRAINER_FAR_POST, STRAINER_POST_WIDTH, 1.0, 1.0),
        AxisAlignedBB.getBoundingBox(STRAINER_FAR_POST, 0.0, STRAINER_FAR_POST, 1.0, 1.0, 1.0),
        AxisAlignedBB.getBoundingBox(
            STRAINER_POST_WIDTH,
            STRAINER_BASKET_BOTTOM,
            0.0,
            STRAINER_FAR_POST,
            STRAINER_BASKET_TOP,
            STRAINER_POST_WIDTH,
        ),
        AxisAlignedBB.getBoundingBox(
            STRAINER_POST_WIDTH,
            STRAINER_BASKET_BOTTOM,
            STRAINER_FAR_POST,
            STRAINER_FAR_POST,
            STRAINER_BASKET_TOP,
            1.0,
        ),
        AxisAlignedBB.getBoundingBox(
            0.0,
            STRAINER_BASKET_BOTTOM,
            STRAINER_POST_WIDTH,
            STRAINER_POST_WIDTH,
            STRAINER_BASKET_TOP,
            STRAINER_FAR_POST,
        ),
        AxisAlignedBB.getBoundingBox(
            STRAINER_FAR_POST,
            STRAINER_BASKET_BOTTOM,
            STRAINER_POST_WIDTH,
            1.0,
            STRAINER_BASKET_TOP,
            STRAINER_FAR_POST,
        ),
    )

private val STRAINER_COLLISION_PARTS: List<AxisAlignedBB> =
    STRAINER_FRAME +
        AxisAlignedBB.getBoundingBox(
            STRAINER_POST_WIDTH,
            STRAINER_BASKET_FLOOR_MIN,
            STRAINER_POST_WIDTH,
            STRAINER_FAR_POST,
            STRAINER_BASKET_BOTTOM,
            STRAINER_FAR_POST,
        )

private val STRAINER_OUTLINE: OutlineShape =
    OutlineShape.of(
        STRAINER_FRAME +
            AxisAlignedBB.getBoundingBox(
                STRAINER_POST_WIDTH,
                STRAINER_BASKET_BOTTOM,
                STRAINER_POST_WIDTH,
                STRAINER_FAR_POST,
                STRAINER_BASKET_BOTTOM,
                STRAINER_FAR_POST,
            )
    )

internal fun registerStrainers() {
    GameRegistry.registerTileEntity(StrainerContents::class.java, "ooen_cribrum:strainer")
    for (wood in VanillaWood.entries) {
        val id = "strainer${wood.suffix}"
        val strainer = Strainer(wood).setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerBlock(strainer, id)
    }
}

internal class Strainer(private val wood: VanillaWood) :
    Block(Material.wood), InspectableBlock, IBlockWithOutlineShape {
    override fun writeInspectionData(
        context: BlockInspectionContext,
        tag: NBTTagCompound,
    ) {
        val contents = context.tile as? StrainerContents ?: return
        val used = (0..<contents.sizeInventory).count { contents.getStackInSlot(it) != null }
        tag.setBoolean("OoenHasWater", context.world.hasWaterSource(context.pos.up()))
        tag.setInteger("OoenCatchSlots", used)
        tag.setInteger("OoenMaxSlots", contents.sizeInventory)
    }

    override fun appendInspectionTooltip(
        context: BlockInspectionContext,
        tooltip: MutableList<String>,
    ) {
        val tag = context.nbt ?: return
        if (!tag.hasKey("OoenMaxSlots")) return
        val used = tag.getInteger("OoenCatchSlots")
        val max = tag.getInteger("OoenMaxSlots")
        if (!tag.getBoolean("OoenHasWater")) {
            tooltip.add(inspectionText("ooen.strainer.needs_water"))
        } else if (used >= max) {
            tooltip.add(inspectionText("ooen.strainer.full", used, max))
        } else {
            tooltip.add(inspectionText("ooen.strainer.catches", used, max))
        }
    }

    init {
        setBlockName("ooen.strainer${wood.suffix}")
        setHardness(STRAINER_HARDNESS)
        setStepSound(soundTypeWood)
    }

    override fun isOpaqueCube(): Boolean = false

    override fun renderAsNormalBlock(): Boolean = false

    override fun getOutlineShape(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): OutlineShape = STRAINER_OUTLINE

    override fun addCollisionBoxesToList(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        mask: AxisAlignedBB,
        list: MutableList<AxisAlignedBB>,
        collidingEntity: Entity?,
    ) {
        for (part in STRAINER_COLLISION_PARTS) {
            val box = part.getOffsetBoundingBox(x.toDouble(), y.toDouble(), z.toDouble())
            if (mask.intersectsWith(box)) list.add(box)
        }
    }

    override fun hasTileEntity(metadata: Int): Boolean = true

    override fun createTileEntity(
        world: World,
        metadata: Int,
    ) = StrainerContents()

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) =
        StrainerRenderer.registerIcons(register)

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        side: Int,
        metadata: Int,
    ): IIcon = wood.log.getIcon(side, wood.logMetadata)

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
        val contents = world.getTileEntity(x, y, z) as? StrainerContents ?: return false
        if (!world.isRemote) {
            for (slot in 0..<contents.sizeInventory) {
                if (contents.collectSlot(slot, player)) break
            }
        }
        return true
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
            if (world.isRemote) null else world.getTileEntity(x, y, z) as? StrainerContents
        if (contents?.collectContents(player) == false) return false
        return super.removedByPlayer(world, player, x, y, z, willHarvest)
    }

    override fun breakBlock(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        block: Block,
        metadata: Int,
    ) {
        val contents =
            if (world.isRemote) null else world.getTileEntity(x, y, z) as? StrainerContents
        if (contents != null) {
            for (slot in 0..<contents.sizeInventory) {
                contents.getStackInSlot(slot)?.let { dropBlockAsItem(world, x, y, z, it) }
            }
        }
        super.breakBlock(world, x, y, z, block, metadata)
    }
}

internal class StrainerContents : ProcessingInventory("tile.ooen.strainer.name", CATCH_SLOTS) {
    private var secondsUntilCatch = MAX_CATCH_SECONDS

    override fun getAccessibleSlotsFromSide(side: Int): IntArray = IntArray(sizeInventory) { it }

    override fun isItemValidForSlot(
        slot: Int,
        stack: ItemStack,
    ): Boolean = false

    override fun canInsertItem(
        slot: Int,
        stack: ItemStack,
        side: Int,
    ): Boolean = false

    override fun canExtractItem(
        slot: Int,
        stack: ItemStack,
        side: Int,
    ): Boolean = true

    override fun updateEntity() {
        val world = worldObj
        if (
            world.isRemote ||
                world.totalWorldTime % 20 != 0L ||
                !world.hasWaterSource(blockPos().up())
        ) {
            return
        }
        val slot = (0..<sizeInventory).firstOrNull { getStackInSlot(it) == null } ?: return
        if (--secondsUntilCatch > 0) {
            markDirty()
        } else {
            val random = world.rand
            secondsUntilCatch =
                MIN_CATCH_SECONDS + random.nextInt(MAX_CATCH_SECONDS - MIN_CATCH_SECONDS + 1)
            // Feed Forge a roll within the chosen fishing category so treasure is never selected.
            val roll = if (random.nextInt(FISH_WEIGHT + JUNK_WEIGHT) < JUNK_WEIGHT) 0f else 1f
            setInventorySlotContents(slot, FishingHooks.getRandomFishable(random, roll))
        }
    }

    override fun writeToNBT(tag: NBTTagCompound) {
        super.writeToNBT(tag)
        tag.setInteger("CatchSeconds", secondsUntilCatch)
    }

    override fun readFromNBT(tag: NBTTagCompound) {
        super.readFromNBT(tag)
        if (tag.hasKey("CatchSeconds")) {
            secondsUntilCatch = tag.getInteger("CatchSeconds").coerceIn(1, MAX_CATCH_SECONDS)
        }
    }
}

@SideOnly(Side.CLIENT)
internal object StrainerRenderer {
    private lateinit var net: IIcon

    fun registerIcons(register: IIconRegister) {
        net = registerMeshIcon(register, "minecraft:wool_colored_white", MeshTier.STRING)
    }

    fun register() {
        OpenBlockRenderer.registerContents(
            STRAINER_POST_WIDTH..STRAINER_FAR_POST,
            StrainerContents::class.java,
        ) {
            Surface(net, STRAINER_BASKET_BOTTOM, doubleSided = true)
        }
    }
}
