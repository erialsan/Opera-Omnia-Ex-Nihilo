package ooen.cribrum

import com.gtnewhorizon.gtnhlib.blockstate.core.BlockPropertyTrait
import com.gtnewhorizon.gtnhlib.blockstate.core.MetaBlockProperty
import cpw.mods.fml.common.eventhandler.Event.Result
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.potion.Potion
import net.minecraft.util.IIcon
import net.minecraft.world.IBlockAccess
import net.minecraft.world.World
import net.minecraftforge.event.ForgeEventFactory
import net.minecraftforge.event.entity.player.PlayerInteractEvent.Action
import ooen.client.OpenBlockRenderer.Surface
import ooen.collectBlockOutput
import ooen.fundamentum.VanillaWood
import ooen.processingWork

internal const val FRAME = 0
internal const val MESH = 1
internal const val COMPRESSED_SIEVE_ROLLS = 7
internal const val LOADED = 2
private const val SIEVE_RADIUS = 2
private const val SIEVE_HARDNESS = 1.5f

internal object SieveStage : MetaBlockProperty<String> {
    override fun getName(): String = "stage"

    override fun getType(): Class<String> = String::class.java

    override fun hasTrait(trait: BlockPropertyTrait): Boolean =
        trait == BlockPropertyTrait.SupportsWorld || trait == BlockPropertyTrait.OnlyNeedsMeta

    override fun getValue(meta: Int): String =
        when (meta) {
            FRAME -> "frame"
            MESH -> "mesh"
            else -> "loaded"
        }

    // The mesh and input are managed by the sieve's tile entity.
    override fun getMeta(
        value: String,
        meta: Int,
    ): Int = meta
}

internal class Sieve(
    private val mesh: Item,
    private val wood: VanillaWood,
    private val compressed: Boolean = false,
) : Block(Material.wood) {
    private lateinit var meshIcons: List<IIcon>

    init {
        val id = if (compressed) "compressed_sieve" else "sieve"
        setBlockName("ooen.$id${wood.suffix}")
        setHardness(SIEVE_HARDNESS)
        setStepSound(soundTypeWood)
    }

    override fun isOpaqueCube(): Boolean = false

    override fun renderAsNormalBlock(): Boolean = false

    override fun getRenderType(): Int = Cribrum.sieveRenderType

    override fun canSilkHarvest(): Boolean = false

    override fun hasTileEntity(metadata: Int): Boolean = true

    override fun createTileEntity(
        world: World,
        metadata: Int,
    ): SieveMeshData = SieveMeshData()

    override fun removedByPlayer(
        world: World,
        player: EntityPlayer,
        x: Int,
        y: Int,
        z: Int,
        willHarvest: Boolean,
    ): Boolean = willHarvest || super.removedByPlayer(world, player, x, y, z, false)

    override fun harvestBlock(
        world: World,
        player: EntityPlayer,
        x: Int,
        y: Int,
        z: Int,
        metadata: Int,
    ) {
        // Keep the tile available until Forge has collected the installed mesh.
        super.harvestBlock(world, player, x, y, z, metadata)
        world.setBlockToAir(x, y, z)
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
        val stage = world.getBlockMetadata(x, y, z)
        val held = player.currentEquippedItem

        fun changeStage(next: Int): Boolean =
            !world.isRemote && world.setBlockMetadataWithNotify(x, y, z, next, 3)

        if (stage >= MESH && player.isSneaking && held == null) {
            val contents = contents(stage, meshData(world, x, y, z))
            if (changeStage(FRAME)) {
                meshData(world, x, y, z)?.setMesh(MeshTier.STRING)
                for (stack in contents) player.collectBlockOutput(world, x, y, z, stack)
            }
            return true
        }
        when (stage) {
            FRAME -> {
                if (held == null || held.item != mesh) return false
                val tier = MeshTier.fromMetadata(held.itemDamage) ?: return false
                if (!tier.isAvailable()) return false
                val data = meshData(world, x, y, z) ?: return false
                if (changeStage(MESH)) {
                    data.setMesh(tier, held)
                    if (!player.capabilities.isCreativeMode) held.stackSize--
                }
            }

            MESH -> {
                if (held == null) return false
                val data = meshData(world, x, y, z) ?: return false
                if (SieveRecipes.inputFor(held, data.tier, compressed) == null) return false
                if (!world.isRemote) loadArea(data, held, player, side)
            }

            else -> {
                val data = meshData(world, x, y, z) ?: return false
                if (!world.isRemote) siftArea(data, player, side)
            }
        }
        return true
    }

    private fun loadArea(
        center: SieveMeshData,
        held: ItemStack,
        player: EntityPlayer,
        side: Int,
    ) {
        val world = center.getWorldObj()

        fun load(data: SieveMeshData): Boolean {
            if (
                !world.setBlockMetadataWithNotify(data.xCoord, data.yCoord, data.zCoord, LOADED, 3)
            ) {
                return false
            }
            data.updateInput(held)
            if (!player.capabilities.isCreativeMode) held.stackSize--
            return true
        }

        if (!load(center)) return
        forEachNeighbor(center) { data ->
            if (held.stackSize <= 0 || data.tier != center.tier) return@forEachNeighbor
            if (data.stage() != MESH || !canUseNeighbor(data, player, side)) return@forEachNeighbor
            if (data.stage() == MESH) load(data)
        }
    }

    private fun siftArea(
        center: SieveMeshData,
        player: EntityPlayer,
        side: Int,
    ) {
        val input = loadedInput(center) ?: return
        val recipe = SieveRecipes.inputFor(input, center.tier, compressed) ?: return
        val progress = center.progress
        if (sift(center, recipe, player)) {
            val world = center.getWorldObj()
            val sound = recipe.block.stepSound
            world.playSoundEffect(
                center.xCoord + 0.5,
                center.yCoord + 0.5,
                center.zCoord + 0.5,
                sound.stepResourcePath,
                (sound.volume + 1.0f) / 8.0f,
                sound.pitch * 0.5f,
            )
        }
        forEachNeighbor(center) { data ->
            if (data.stage() < LOADED || data.tier != center.tier) return@forEachNeighbor
            if (
                data.progress != progress || !ItemStack.areItemStacksEqual(loadedInput(data), input)
            ) {
                return@forEachNeighbor
            }
            if (!canUseNeighbor(data, player, side)) return@forEachNeighbor
            if (data.stage() >= LOADED) sift(data, recipe, player)
        }
    }

    private fun sift(
        data: SieveMeshData,
        input: SieveRecipes.Input,
        player: EntityPlayer,
    ): Boolean {
        val world = data.getWorldObj()
        val x = data.xCoord
        val y = data.yCoord
        val z = data.zCoord
        val installedMesh = data.meshStack(mesh)
        val haste = player.getActivePotionEffect(Potion.digSpeed)?.let { it.amplifier + 1 } ?: 0
        if (!data.advance(processingWork(installedMesh) * (1 + haste))) return false
        val progress = data.progress
        if (
            progress == SIFT_COMPLETE_PROGRESS && world.setBlockMetadataWithNotify(x, y, z, MESH, 3)
        ) {
            data.updateInput(null)
            val batches = if (compressed) COMPRESSED_SIEVE_ROLLS else 1
            SieveRecipes.roll(input, data.tier, world.rand, installedMesh, batches) { stack ->
                player.collectBlockOutput(world, x, y, z, stack)
            }
        }
        return true
    }

    private inline fun forEachNeighbor(
        center: SieveMeshData,
        visit: (SieveMeshData) -> Unit,
    ) {
        if (compressed) return
        val world = center.getWorldObj()
        val y = center.yCoord
        for (offsetX in -SIEVE_RADIUS..SIEVE_RADIUS) {
            for (offsetZ in -SIEVE_RADIUS..SIEVE_RADIUS) {
                if (offsetX == 0 && offsetZ == 0) continue
                val sieveX = center.xCoord + offsetX
                val sieveZ = center.zCoord + offsetZ
                if (!world.blockExists(sieveX, y, sieveZ)) continue
                val neighbor = world.getBlock(sieveX, y, sieveZ) as? Sieve ?: continue
                if (neighbor.compressed) continue
                val data = meshData(world, sieveX, y, sieveZ) ?: continue
                visit(data)
            }
        }
    }

    private fun SieveMeshData.stage(): Int = getWorldObj().getBlockMetadata(xCoord, yCoord, zCoord)

    private fun canUseNeighbor(
        data: SieveMeshData,
        player: EntityPlayer,
        side: Int,
    ): Boolean {
        val world = data.getWorldObj()
        val x = data.xCoord
        val y = data.yCoord
        val z = data.zCoord
        if (!world.canMineBlock(player, x, y, z)) return false
        val event =
            ForgeEventFactory.onPlayerInteract(
                player,
                Action.RIGHT_CLICK_BLOCK,
                x,
                y,
                z,
                side,
                world,
            )
        if (event.isCanceled || event.useBlock == Result.DENY) return false
        return world.getTileEntity(x, y, z) === data
    }

    override fun getDrops(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        metadata: Int,
        fortune: Int,
    ): ArrayList<ItemStack> =
        arrayListOf(ItemStack(this)).apply {
            if (metadata >= MESH) addAll(contents(metadata, meshData(world, x, y, z)))
        }

    private fun contents(
        stage: Int,
        data: SieveMeshData?,
    ): List<ItemStack> = buildList {
        add(installedMesh(data))
        if (stage >= LOADED) loadedInput(data)?.copy()?.let(::add)
    }

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) {
        meshIcons =
            MeshTier.entries.map { registerMeshIcon(register, "minecraft:wool_colored_white", it) }
    }

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        side: Int,
        metadata: Int,
    ): IIcon =
        if (compressed) {
            wood.log.getIcon(side, wood.logMetadata)
        } else {
            Blocks.planks.getIcon(side, wood.metadata)
        }

    @SideOnly(Side.CLIENT)
    fun installedMeshIcon(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ): IIcon = meshIcons[(meshData(world, x, y, z)?.tier ?: MeshTier.STRING).ordinal]

    @SideOnly(Side.CLIENT)
    fun loadedInputSurface(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
        height: Double,
    ): Surface {
        val stack = loadedInput(meshData(world, x, y, z))
        if (stack != null) {
            val block = Block.getBlockFromItem(stack.item)
            val icon = block.getIcon(1, stack.itemDamage)
            if (icon != null) {
                return Surface(
                    icon,
                    height,
                    block.getRenderColor(stack.itemDamage),
                    doubleSided = true,
                )
            }
        }
        return Surface(installedMeshIcon(world, x, y, z), height, doubleSided = true)
    }

    fun installedMesh(data: SieveMeshData?): ItemStack = data?.meshStack(mesh) ?: ItemStack(mesh)

    // Older saves only recorded the mesh tier. Every loaded sieve then held dirt.
    fun loadedInput(data: SieveMeshData?): ItemStack? =
        data?.input ?: if (compressed) null else ItemStack(Blocks.dirt)

    private fun meshData(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ): SieveMeshData? = world.getTileEntity(x, y, z) as? SieveMeshData
}
