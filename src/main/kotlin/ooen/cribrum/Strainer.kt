package ooen.cribrum

import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.IIcon
import net.minecraft.world.World
import net.minecraftforge.common.FishingHooks
import ooen.ProcessingInventory
import ooen.client.OpenBlockRenderer
import ooen.client.OpenBlockRenderer.Part
import ooen.client.OpenBlockRenderer.Surface
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.VanillaWood

private const val MIN_CATCH_SECONDS = 60
private const val MAX_CATCH_SECONDS = 300
private const val CATCH_SLOTS = 8
private const val FISH_WEIGHT = 85
private const val JUNK_WEIGHT = 10
private const val STRAINER_HARDNESS = 1.5f

internal fun registerStrainers() {
    GameRegistry.registerTileEntity(StrainerContents::class.java, "ooen_cribrum:strainer")
    for (wood in VanillaWood.entries) {
        val id = "strainer${wood.suffix}"
        val strainer = Strainer(wood).setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerBlock(strainer, id)
        GameRegistry.addShapedRecipe(
            ItemStack(strainer),
            "LSL",
            "SSS",
            "LSL",
            'L',
            ItemStack(wood.log, 1, wood.logMetadata),
            'S',
            Items.string,
        )
    }
}

internal class Strainer(private val wood: VanillaWood) : Block(Material.wood) {
    init {
        setBlockName("ooen.strainer${wood.suffix}")
        setHardness(STRAINER_HARDNESS)
        setStepSound(soundTypeWood)
    }

    override fun isOpaqueCube(): Boolean = false

    override fun renderAsNormalBlock(): Boolean = false

    override fun getRenderType(): Int = Cribrum.strainerRenderType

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
            for (slot in 0 until contents.sizeInventory) {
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
            for (slot in 0 until contents.sizeInventory) {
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
        if (world.isRemote || world.totalWorldTime % 20 != 0L || !hasWaterSourceAbove(world)) return
        val slot = (0 until sizeInventory).firstOrNull { getStackInSlot(it) == null } ?: return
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

    private fun hasWaterSourceAbove(world: World): Boolean {
        if (yCoord + 1 >= world.height) return false
        val above = world.getBlock(xCoord, yCoord + 1, zCoord)
        return (above === Blocks.water || above === Blocks.flowing_water) &&
            world.getBlockMetadata(xCoord, yCoord + 1, zCoord) == 0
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
    private const val POST_WIDTH = 2.0 / 16
    private const val FAR_POST = 1.0 - POST_WIDTH
    private const val BASKET_BOTTOM = 3.0 / 16
    private const val BASKET_TOP = 14.0 / 16
    private lateinit var net: IIcon

    private val frame =
        listOf(
            Part(0.0, 0.0, 0.0, POST_WIDTH, 1.0, POST_WIDTH),
            Part(FAR_POST, 0.0, 0.0, 1.0, 1.0, POST_WIDTH),
            Part(0.0, 0.0, FAR_POST, POST_WIDTH, 1.0, 1.0),
            Part(FAR_POST, 0.0, FAR_POST, 1.0, 1.0, 1.0),
            Part(POST_WIDTH, BASKET_BOTTOM, 0.0, FAR_POST, BASKET_TOP, POST_WIDTH),
            Part(POST_WIDTH, BASKET_BOTTOM, FAR_POST, FAR_POST, BASKET_TOP, 1.0),
            Part(0.0, BASKET_BOTTOM, POST_WIDTH, POST_WIDTH, BASKET_TOP, FAR_POST),
            Part(FAR_POST, BASKET_BOTTOM, POST_WIDTH, 1.0, BASKET_TOP, FAR_POST),
        )

    fun registerIcons(register: IIconRegister) {
        net = registerMeshIcon(register, "minecraft:wool_colored_white", MeshTier.STRING)
    }

    fun register(): Int =
        OpenBlockRenderer.register(frame, POST_WIDTH, FAR_POST) { _, _, _, _, _, _ ->
            Surface(net, BASKET_BOTTOM, doubleSided = true)
        }
}
