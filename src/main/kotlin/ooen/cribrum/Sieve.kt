package ooen.cribrum

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.potion.Potion
import net.minecraft.util.IIcon
import net.minecraft.world.IBlockAccess
import net.minecraft.world.World
import ooen.client.OpenBlockRenderer.Surface
import ooen.fundamentum.VanillaWood
import ooen.processingWork

internal const val FRAME = 0
internal const val MESH = 1
internal const val COMPRESSED_SIEVE_ROLLS = 7
internal const val LOADED = 2
private const val SIEVE_RADIUS = 2

internal class Sieve(
    private val mesh: Item,
    private val wood: VanillaWood,
    private val compressed: Boolean = false,
) : Block(Material.wood) {
    private lateinit var meshIcons: List<IIcon>

    init {
        val id = if (compressed) "compressed_sieve" else "sieve"
        setBlockName("ooen.$id${wood.suffix}")
        setHardness(1.5f)
        setStepSound(soundTypeWood)
        setBlockBounds(0f, 0f, 0f, 1f, 0.75f, 1f)
    }

    override fun isOpaqueCube(): Boolean = false

    override fun renderAsNormalBlock(): Boolean = false

    override fun getRenderType(): Int = Cribrum.sieveRenderType

    override fun canSilkHarvest(): Boolean = false

    override fun hasTileEntity(metadata: Int): Boolean = true

    override fun createTileEntity(world: World, metadata: Int): SieveMeshData = SieveMeshData()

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
                for (stack in contents) {
                    if (!player.inventory.addItemStackToInventory(stack)) {
                        dropBlockAsItem(world, x, y, z, stack)
                    }
                }
            }
            return true
        }
        when (stage) {
            FRAME -> {
                if (held == null || held.item != mesh) return false
                val tier = MeshTier.entries.getOrNull(held.itemDamage) ?: return false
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
                if (SieveRecipes.manualInput(held, data.tier, compressed) == null) return false
                if (!world.isRemote) loadArea(world, x, y, z, data, held, player)
            }
            else -> {
                val data = meshData(world, x, y, z) ?: return false
                if (!world.isRemote) siftArea(world, x, y, z, data, player)
            }
        }
        return true
    }

    private fun loadArea(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        center: SieveMeshData,
        held: ItemStack,
        player: EntityPlayer,
    ) {
        fun load(sieveX: Int, sieveZ: Int, data: SieveMeshData): Boolean {
            if (!world.setBlockMetadataWithNotify(sieveX, y, sieveZ, LOADED, 3)) return false
            data.updateInput(held)
            if (!player.capabilities.isCreativeMode) held.stackSize--
            return true
        }

        if (!load(x, z, center)) return
        forEachNeighbor(world, x, y, z) { sieveX, sieveZ, data ->
            if (
                held.stackSize > 0 &&
                    data.tier == center.tier &&
                    world.getBlockMetadata(sieveX, y, sieveZ) == MESH
            ) {
                load(sieveX, sieveZ, data)
            }
        }
    }

    private fun siftArea(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        center: SieveMeshData,
        player: EntityPlayer,
    ) {
        val input = loadedInput(center) ?: return
        val recipe = SieveRecipes.manualInput(input, center.tier, compressed) ?: return
        val progress = center.progress
        sift(world, x, y, z, center, recipe, player)
        forEachNeighbor(world, x, y, z) { sieveX, sieveZ, data ->
            if (
                world.getBlockMetadata(sieveX, y, sieveZ) >= LOADED &&
                    data.tier == center.tier &&
                    data.progress == progress &&
                    ItemStack.areItemStacksEqual(loadedInput(data), input)
            ) {
                sift(world, sieveX, y, sieveZ, data, recipe, player)
            }
        }
    }

    private fun sift(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        data: SieveMeshData,
        input: SieveRecipes.Input,
        player: EntityPlayer,
    ) {
        val installedMesh = data.meshStack(mesh)
        val haste = player.getActivePotionEffect(Potion.digSpeed)?.let { it.amplifier + 1 } ?: 0
        if (!data.advance(processingWork(installedMesh) * (1 + haste))) return
        val progress = data.progress
        if (progress == 100 && world.setBlockMetadataWithNotify(x, y, z, MESH, 3)) {
            val fortune =
                EnchantmentHelper.getEnchantmentLevel(Enchantment.fortune.effectId, installedMesh)
            data.updateInput(null)
            repeat(if (compressed) COMPRESSED_SIEVE_ROLLS else 1) {
                for (stack in SieveRecipes.rollManually(input, data.tier, world.rand, fortune)) {
                    dropBlockAsItem(world, x, y, z, stack)
                }
            }
            val fishingLuck =
                EnchantmentHelper.getEnchantmentLevel(LUCK_OF_THE_SEA.effectId, installedMesh)
                    .coerceIn(0, LUCK_OF_THE_SEA.maxLevel)
            if (fishingLuck > 0) {
                val count =
                    Math.round(world.rand.nextGaussian() + fishingLuck / 2.0)
                        .toInt()
                        .coerceIn(0, fishingLuck)
                repeat(count) {
                    val variant =
                        when (world.rand.nextInt(7)) {
                            3,
                            4 -> 1
                            5 -> 2
                            6 -> 3
                            else -> 0
                        }
                    dropBlockAsItem(world, x, y, z, ItemStack(Items.fish, 1, variant))
                }
            }
        }
    }

    private inline fun forEachNeighbor(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        visit: (Int, Int, SieveMeshData) -> Unit,
    ) {
        if (compressed) return
        for (offsetX in -SIEVE_RADIUS..SIEVE_RADIUS) {
            for (offsetZ in -SIEVE_RADIUS..SIEVE_RADIUS) {
                if (offsetX == 0 && offsetZ == 0) continue
                val sieveX = x + offsetX
                val sieveZ = z + offsetZ
                if (!world.blockExists(sieveX, y, sieveZ)) continue
                val neighbor = world.getBlock(sieveX, y, sieveZ) as? Sieve ?: continue
                if (neighbor.compressed != compressed) continue
                val data = meshData(world, sieveX, y, sieveZ) ?: continue
                visit(sieveX, sieveZ, data)
            }
        }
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

    private fun contents(stage: Int, data: SieveMeshData?): List<ItemStack> = buildList {
        add(installedMesh(data))
        if (stage >= LOADED) loadedInput(data)?.copy()?.let(::add)
    }

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) {
        meshIcons =
            MeshTier.entries.map { registerMeshIcon(register, "minecraft:wool_colored_white", it) }
    }

    @SideOnly(Side.CLIENT)
    override fun getIcon(side: Int, metadata: Int): IIcon =
        if (compressed) wood.log.getIcon(side, wood.logMetadata)
        else Blocks.planks.getIcon(side, wood.metadata)

    @SideOnly(Side.CLIENT)
    fun installedMeshIcon(world: IBlockAccess, x: Int, y: Int, z: Int): IIcon =
        meshIcons[(meshData(world, x, y, z)?.tier ?: MeshTier.STRING).ordinal]

    @SideOnly(Side.CLIENT)
    fun loadedInputSurface(world: IBlockAccess, x: Int, y: Int, z: Int, height: Double): Surface {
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

    private fun meshData(world: IBlockAccess, x: Int, y: Int, z: Int): SieveMeshData? =
        world.getTileEntity(x, y, z) as? SieveMeshData
}
