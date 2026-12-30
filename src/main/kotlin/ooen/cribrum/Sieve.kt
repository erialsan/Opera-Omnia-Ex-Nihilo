package ooen.cribrum

import com.gtnewhorizon.gtnhlib.api.IBlockWithOutlineShape
import com.gtnewhorizon.gtnhlib.api.OutlineShape
import com.gtnewhorizon.gtnhlib.api.blockstate.ContextualProperty
import com.gtnewhorizon.gtnhlib.api.blockstate.IBlockWithProperties
import com.gtnewhorizon.gtnhlib.api.blockstate.PropertyDefinition
import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import com.gtnewhorizon.gtnhlib.blockpos.IBlockPos
import cpw.mods.fml.common.eventhandler.Event.Result
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.entity.Entity
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.potion.Potion
import net.minecraft.util.AxisAlignedBB
import net.minecraft.util.IIcon
import net.minecraft.world.IBlockAccess
import net.minecraft.world.World
import net.minecraftforge.common.util.FakePlayer
import net.minecraftforge.event.ForgeEventFactory
import net.minecraftforge.event.entity.player.PlayerInteractEvent.Action
import ooen.client.OpenBlockRenderer.Surface
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.VanillaWood
import ooen.core.blockExists
import ooen.core.blockPos
import ooen.core.canMineBlock
import ooen.core.getBlock
import ooen.core.getBlockMetadata
import ooen.core.getTileEntity
import ooen.tool.processingWork
import ooen.vessel.BlockInspectionContext
import ooen.vessel.InspectableBlock
import ooen.vessel.inspectionText

internal val COMPRESSED_SIEVE_ROLLS: Int
    get() = CribrumConfig.sieve.compressedSieveRolls
private const val SIEVE_HARDNESS = 1.5f
internal const val SIEVE_INNER_MIN = 1.0 / 16
internal const val SIEVE_INNER_MAX = 15.0 / 16
private const val SIEVE_NEAR_LEG_END = 2.0 / 16
private const val SIEVE_FAR_LEG_START = 14.0 / 16
private const val SIEVE_RIM_BASE = 11.0 / 16
private const val SIEVE_MESH_FLOOR_MIN = 12.5 / 16
internal const val SIEVE_MESH_HEIGHT = 13.5 / 16

private val SIEVE_FRAME: List<AxisAlignedBB> =
    listOf(
        AxisAlignedBB.getBoundingBox(
            SIEVE_INNER_MIN,
            0.0,
            SIEVE_INNER_MIN,
            SIEVE_NEAR_LEG_END,
            1.0,
            SIEVE_NEAR_LEG_END,
        ),
        AxisAlignedBB.getBoundingBox(
            SIEVE_FAR_LEG_START,
            0.0,
            SIEVE_INNER_MIN,
            SIEVE_INNER_MAX,
            1.0,
            SIEVE_NEAR_LEG_END,
        ),
        AxisAlignedBB.getBoundingBox(
            SIEVE_INNER_MIN,
            0.0,
            SIEVE_FAR_LEG_START,
            SIEVE_NEAR_LEG_END,
            1.0,
            SIEVE_INNER_MAX,
        ),
        AxisAlignedBB.getBoundingBox(
            SIEVE_FAR_LEG_START,
            0.0,
            SIEVE_FAR_LEG_START,
            SIEVE_INNER_MAX,
            1.0,
            SIEVE_INNER_MAX,
        ),
        AxisAlignedBB.getBoundingBox(0.0, SIEVE_RIM_BASE, 0.0, 1.0, 1.0, SIEVE_INNER_MIN),
        AxisAlignedBB.getBoundingBox(0.0, SIEVE_RIM_BASE, SIEVE_INNER_MAX, 1.0, 1.0, 1.0),
        AxisAlignedBB.getBoundingBox(
            0.0,
            SIEVE_RIM_BASE,
            SIEVE_INNER_MIN,
            SIEVE_INNER_MIN,
            1.0,
            SIEVE_INNER_MAX,
        ),
        AxisAlignedBB.getBoundingBox(
            SIEVE_INNER_MAX,
            SIEVE_RIM_BASE,
            SIEVE_INNER_MIN,
            1.0,
            1.0,
            SIEVE_INNER_MAX,
        ),
    )

private val SIEVE_COLLISION_PARTS: List<AxisAlignedBB> =
    SIEVE_FRAME +
        AxisAlignedBB.getBoundingBox(
            SIEVE_INNER_MIN,
            SIEVE_MESH_FLOOR_MIN,
            SIEVE_INNER_MIN,
            SIEVE_INNER_MAX,
            SIEVE_MESH_HEIGHT,
            SIEVE_INNER_MAX,
        )

// Include a clickable mesh plane so right-clicking the open center still targets the sieve.
private val SIEVE_OUTLINE: OutlineShape =
    OutlineShape.of(
        SIEVE_FRAME +
            AxisAlignedBB.getBoundingBox(
                SIEVE_INNER_MIN,
                SIEVE_MESH_HEIGHT,
                SIEVE_INNER_MIN,
                SIEVE_INNER_MAX,
                SIEVE_MESH_HEIGHT,
                SIEVE_INNER_MAX,
            )
    )

internal enum class SieveStage {
    FRAME,
    MESH,
    LOADED,
}

internal val SIEVE_STAGE: ContextualProperty<SieveStage> =
    ContextualProperty.ofEnum("stage", SieveStage.FRAME) { world, x, y, z, _ ->
        val data = world.getTileEntity(x, y, z) as? SieveMeshData
        when {
            data?.input != null -> SieveStage.LOADED
            data?.mesh != null -> SieveStage.MESH
            else -> SieveStage.FRAME
        }
    }

internal class Sieve(
    private val mesh: Item,
    private val wood: VanillaWood,
    private val compressedBase: ((ItemStack) -> ItemStack?)? = null,
) : Block(Material.wood), InspectableBlock, IBlockWithOutlineShape, IBlockWithProperties {
    override fun defineProperties(builder: PropertyDefinition.Builder) {
        builder.add(SIEVE_STAGE)
    }

    override fun writeInspectionData(
        context: BlockInspectionContext,
        tag: NBTTagCompound,
    ) {
        tag.setInteger("OoenProgress", (context.tile as? SieveMeshData)?.progress ?: 0)
    }

    override fun appendInspectionTooltip(
        context: BlockInspectionContext,
        tooltip: MutableList<String>,
    ) {
        val data = context.tile as? SieveMeshData
        val meshStack = data?.mesh
        if (meshStack == null) {
            tooltip.add(inspectionText("ooen.sieve.no_mesh"))
        } else {
            tooltip.add(inspectionText("ooen.sieve.mesh", meshStack.displayName))
        }
        data?.input?.let {
            tooltip.add(inspectionText("ooen.tooltip.input", it.displayName))
            val progress = context.nbt?.getInteger("OoenProgress") ?: data.progress
            tooltip.add(inspectionText("ooen.sieve.progress", progress))
        }
    }

    private lateinit var meshIcons: List<IIcon>
    val compressed = compressedBase != null

    init {
        val id = if (compressed) "compressed_sieve" else "sieve"
        setBlockName("ooen.$id${wood.suffix}")
        setHardness(SIEVE_HARDNESS)
        setStepSound(soundTypeWood)
    }

    override fun isOpaqueCube(): Boolean = false

    override fun renderAsNormalBlock(): Boolean = false

    override fun getOutlineShape(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): OutlineShape = SIEVE_OUTLINE

    override fun addCollisionBoxesToList(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        mask: AxisAlignedBB,
        list: MutableList<AxisAlignedBB>,
        collidingEntity: Entity?,
    ) {
        for (part in SIEVE_COLLISION_PARTS) {
            val box = part.getOffsetBoundingBox(x.toDouble(), y.toDouble(), z.toDouble())
            if (mask.intersectsWith(box)) list.add(box)
        }
    }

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
    ): Boolean {
        if (!world.isRemote) {
            val data = meshData(world, x, y, z)
            if (data != null && (willHarvest || data.hasPendingOutput)) {
                // A rejected drop must remain in the tile for the next collection attempt.
                data.collectOutput(player)
                if (!data.hasPendingOutput) {
                    data.removeMesh()
                    data.collectOutput(player)
                }
                if (data.hasPendingOutput) return false
            }
        }
        return willHarvest || super.removedByPlayer(world, player, x, y, z, false)
    }

    override fun harvestBlock(
        world: World,
        player: EntityPlayer,
        x: Int,
        y: Int,
        z: Int,
        metadata: Int,
    ) {
        // Forge gathers the frame drop before the tile is removed.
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
        if (player is FakePlayer && !Cribrum.automatedHandSieves) return false
        val data = meshData(world, x, y, z) ?: return false
        val held = player.currentEquippedItem
        val tier = data.tier
        return when {
            data.hasPendingOutput -> {
                if (!world.isRemote) data.collectOutput(player)
                true
            }

            tier == null -> {
                installHeldMesh(data, held, player)
            }

            player.isSneaking && held == null -> {
                if (!world.isRemote) {
                    data.removeMesh()
                    data.collectOutput(player)
                }
                true
            }

            data.input == null -> {
                loadHeldInput(data, tier, held, player, side)
            }

            else -> {
                if (!world.isRemote) siftArea(data, tier, player, side)
                true
            }
        }
    }

    private fun installHeldMesh(
        data: SieveMeshData,
        held: ItemStack?,
        player: EntityPlayer,
    ): Boolean {
        val stack = held?.takeIf { it.item == mesh && it.stackSize > 0 } ?: return false
        val tier =
            MeshTier.fromMetadata(stack.itemDamage)?.takeIf(MeshTier::isAvailable) ?: return false
        if (!data.worldObj.isRemote) {
            data.installMesh(stack)
            if (!player.capabilities.isCreativeMode) stack.stackSize--
            tier.achievement()?.let { OoenAchievements.grant(player, it) }
            if (stack.isItemEnchanted) {
                OoenAchievements.grant(player, OoenAchievement.ENCHANTED_MESH)
            }
        }
        return true
    }

    private fun loadHeldInput(
        data: SieveMeshData,
        tier: MeshTier,
        held: ItemStack?,
        player: EntityPlayer,
        side: Int,
    ): Boolean {
        if (held == null || recipeInput(held, tier, data.hasWaterAbove()) == null) return false
        if (!data.worldObj.isRemote) loadArea(data, held, player, side)
        return true
    }

    private fun loadArea(
        center: SieveMeshData,
        held: ItemStack,
        player: EntityPlayer,
        side: Int,
    ) {
        val tier = center.tier ?: return

        fun load(data: SieveMeshData) {
            data.updateInput(held)
            if (!player.capabilities.isCreativeMode) held.stackSize--
        }

        load(center)
        forEachNeighbor(center, player) { data ->
            fun canLoad() =
                !data.hasPendingOutput &&
                    held.stackSize > 0 &&
                    data.tier == tier &&
                    data.input == null &&
                    recipeInput(held, tier, data.hasWaterAbove()) != null
            if (canLoad() && canUseNeighbor(data, player, side) && canLoad()) load(data)
        }
    }

    private fun siftArea(
        center: SieveMeshData,
        tier: MeshTier,
        player: EntityPlayer,
        side: Int,
    ) {
        val input = center.input ?: return
        val recipe = recipeInput(input, tier, center.hasWaterAbove()) ?: return
        val progress = center.progress
        if (!sift(center, recipe, tier, player)) return
        var siftedCount = 1
        val world = center.worldObj
        val sound = recipe.block.stepSound
        world.playSoundEffect(
            center.xCoord + 0.5,
            center.yCoord + 0.5,
            center.zCoord + 0.5,
            sound.stepResourcePath,
            (sound.volume + 1.0f) / 8.0f,
            sound.pitch * 0.5f,
        )
        forEachNeighbor(center, player) { data ->
            fun matches() =
                !data.hasPendingOutput &&
                    data.tier == tier &&
                    data.progress == progress &&
                    ItemStack.areItemStacksEqual(data.input, input)
            if (matches() && canUseNeighbor(data, player, side) && matches()) {
                recipeInput(input, tier, data.hasWaterAbove())?.let {
                    if (sift(data, it, tier, player)) siftedCount++
                }
            }
        }
        checkFullSieveArrayAchievement(player, compressed, siftedCount)
    }

    fun recipeInput(
        stack: ItemStack,
        tier: MeshTier,
        hasWater: Boolean = false,
    ): SieveRecipes.Input? {
        if (stack.stackSize <= 0) return null
        val input =
            if (compressedBase == null) {
                SieveRecipes.Input.fromStack(stack)
            } else {
                compressedBase.invoke(stack)?.let(SieveRecipes.Input::fromStack)
            }
        return input?.let { SieveRecipes.inputFor(it, tier, hasWater) }
    }

    fun siftMechanically(data: SieveMeshData): Boolean {
        if (compressed || data.hasPendingOutput) return false
        val stack = data.input ?: return false
        val tier = data.tier ?: return false
        val input = recipeInput(stack, tier, data.hasWaterAbove()) ?: return false
        return sift(data, input, tier, player = null)
    }

    private fun sift(
        data: SieveMeshData,
        input: SieveRecipes.Input,
        tier: MeshTier,
        player: EntityPlayer?,
    ): Boolean {
        val world = data.worldObj
        val installedMesh = data.mesh ?: return false
        val haste = player?.getActivePotionEffect(Potion.digSpeed)?.let { it.amplifier + 1 } ?: 0
        val advanced =
            data.advance(
                processingWork(installedMesh) * (1 + haste),
                bypassCooldown = player == null,
            )
        if (advanced && data.progress == SIFT_COMPLETE_PROGRESS) {
            val batches = if (compressed) COMPRESSED_SIEVE_ROLLS else 1
            val hasWater = data.hasWaterAbove()
            val eligible = SieveRecipes.dropsFor(input).filter { hasWater || !it.requiresWater }
            val drops = SieveRecipes.rollDrops(eligible, tier, world.rand, installedMesh, batches)
            data.finishSifting(drops)
            player?.let {
                data.collectOutput(it)
                if (compressed) OoenAchievements.grant(it, OoenAchievement.COMPRESSED_SIEVE)
            }
        }
        return advanced
    }

    private inline fun forEachNeighbor(
        center: SieveMeshData,
        player: EntityPlayer,
        visit: (SieveMeshData) -> Unit,
    ) {
        if (player is FakePlayer && Cribrum.limitAutomatedHandSieves) return
        val enabled =
            if (compressed) Cribrum.simultaneousCompressedSieves else Cribrum.simultaneousSieves
        if (!enabled) return
        val range = Cribrum.sieveRange
        val world = center.worldObj
        val origin = center.blockPos()
        for (pos in
            BlockPos.getAllInBox(
                origin.x - range,
                origin.y,
                origin.z - range,
                origin.x + range,
                origin.y,
                origin.z + range,
            )) {
            if (pos == origin) continue
            neighborData(world, pos, compressed)?.let(visit)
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
            meshData(world, x, y, z)?.let { addAll(it.contents()) }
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

    @SideOnly(Side.CLIENT) fun installedMeshIcon(tier: MeshTier): IIcon = meshIcons[tier.ordinal]

    @SideOnly(Side.CLIENT)
    fun loadedInputSurface(
        stack: ItemStack,
        tier: MeshTier,
        height: Double,
    ): Surface {
        val block = Block.getBlockFromItem(stack.item)
        val icon =
            block.getIcon(1, stack.itemDamage)
                ?: return Surface(installedMeshIcon(tier), height, doubleSided = true)
        return Surface(icon, height, block.getRenderColor(stack.itemDamage), doubleSided = true)
    }
}

private fun checkFullSieveArrayAchievement(
    player: EntityPlayer,
    compressed: Boolean,
    siftedCount: Int,
) {
    val sideLength = Cribrum.sieveRange * 2 + 1
    val fullGrid = maxOf(2, sideLength * sideLength)
    if (!compressed && siftedCount >= fullGrid) {
        OoenAchievements.grant(player, OoenAchievement.FULL_SIEVE_ARRAY)
    }
}

private fun neighborData(
    world: World,
    pos: IBlockPos,
    compressed: Boolean,
): SieveMeshData? {
    if (!world.blockExists(pos)) return null
    val neighbor = world.getBlock(pos) as? Sieve
    return if (neighbor?.compressed == compressed) meshData(world, pos) else null
}

private fun canUseNeighbor(
    data: SieveMeshData,
    player: EntityPlayer,
    side: Int,
): Boolean {
    val world = data.worldObj
    val pos = data.blockPos()
    if (!world.canMineBlock(player, pos)) return false
    val event =
        ForgeEventFactory.onPlayerInteract(
            player,
            Action.RIGHT_CLICK_BLOCK,
            pos.x,
            pos.y,
            pos.z,
            side,
            world,
        )
    return !event.isCanceled && event.useBlock != Result.DENY && world.getTileEntity(pos) === data
}

private fun meshData(
    world: IBlockAccess,
    pos: IBlockPos,
): SieveMeshData? = world.getTileEntity(pos) as? SieveMeshData

private fun meshData(
    world: IBlockAccess,
    x: Int,
    y: Int,
    z: Int,
): SieveMeshData? = world.getTileEntity(x, y, z) as? SieveMeshData

// A source directly above the frame is the 1.7.10 equivalent of waterlogging.
internal fun SieveMeshData.hasWaterAbove(): Boolean = worldObj.hasWaterSource(blockPos().up())

internal fun World.hasWaterSource(pos: IBlockPos): Boolean {
    if (pos.y >= height) return false
    val water = getBlock(pos)
    return (water === Blocks.water || water === Blocks.flowing_water) && getBlockMetadata(pos) == 0
}
