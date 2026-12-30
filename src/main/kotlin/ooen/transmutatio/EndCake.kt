package ooen.transmutatio

import com.gtnewhorizon.gtnhlib.api.blockstate.IBlockWithProperties
import com.gtnewhorizon.gtnhlib.api.blockstate.MetaProperty
import com.gtnewhorizon.gtnhlib.api.blockstate.PropertyDefinition
import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.BlockCake
import net.minecraft.block.BlockEndPortal
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.potion.Potion
import net.minecraft.potion.PotionEffect
import net.minecraft.world.World
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.getBlock
import ooen.core.setBlockMetadataWithNotify
import ooen.core.setBlockToAir

private const val LAST_SLICE_METADATA = 6
private const val SLICE_SATURATION = 0.1f
private val END_REFILL_TICKS: Int
    get() = TransmutatioConfig.endCake.regenTicks
private const val ARRIVAL_RESISTANCE_TICKS = 200

internal val END_CAKE_BITES: MetaProperty<Int> =
    MetaProperty.ofInteger("bites", 0, 15, MetaProperty.bits(0, 3))

internal class EndCake(private val allowEatingWhileFull: () -> Boolean) :
    BlockCake(), IBlockWithProperties {
    override fun defineProperties(builder: PropertyDefinition.Builder) {
        builder.add(END_CAKE_BITES)
    }

    constructor(allowEatingWhileFull: Boolean) : this({ allowEatingWhileFull })

    init {
        setBlockName("ooen.end_cake")
        setBlockTextureName("ooen_transmutatio:end_cake")
        setHardness(0.5f)
        setStepSound(soundTypeCloth)
        // BlockCake enables random ticks, but refills must use the scheduled interval.
        setTickRandomly(false)
    }

    override fun onBlockAdded(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ) {
        if (
            !world.isRemote &&
                world.provider.dimensionId == 1 &&
                world.getBlockMetadata(x, y, z) > 0
        ) {
            world.scheduleBlockUpdate(x, y, z, this, END_REFILL_TICKS)
        }
    }

    override fun updateTick(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        random: java.util.Random,
    ) {
        if (world.isRemote || world.provider.dimensionId != 1) return
        val bites = world.getBlockMetadata(x, y, z)
        if (bites > 0) {
            world.setBlockMetadataWithNotify(x, y, z, bites - 1, 3)
            if (bites > 1) world.scheduleBlockUpdate(x, y, z, this, END_REFILL_TICKS)
        }
    }

    @SideOnly(Side.CLIENT)
    override fun getItem(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): Item = Item.getItemFromBlock(this)

    // Only right-clicking the cake can eat it or activate the portal.
    override fun onBlockClicked(
        world: World,
        x: Int,
        y: Int,
        z: Int,
        player: EntityPlayer,
    ) {}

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
        val held = player.currentEquippedItem
        val pos = BlockPos(x, y, z)
        val bites = world.getBlockMetadata(x, y, z)
        return if (held != null) {
            refill(world, pos, bites, held, player)
        } else {
            eat(world, pos, bites, player)
        }
    }

    private fun refill(
        world: World,
        pos: BlockPos,
        bites: Int,
        held: ItemStack,
        player: EntityPlayer,
    ): Boolean {
        if (held.item != Items.ender_eye || bites <= 0) return false
        if (!world.isRemote && world.setBlockMetadataWithNotify(pos, bites - 1, 3)) {
            if (!player.capabilities.isCreativeMode) held.stackSize--
        }
        return true
    }

    private fun eat(
        world: World,
        pos: BlockPos,
        bites: Int,
        player: EntityPlayer,
    ): Boolean {
        val canTravel =
            player.ridingEntity == null && player.riddenByEntity == null && player.dimension != 1
        return when {
            player.capabilities.isCreativeMode && canTravel -> {
                if (!world.isRemote) {
                    OoenAchievements.grant(player, OoenAchievement.END_CAKE)
                    player.travelToDimension(1)
                }
                true
            }

            !player.canEat(allowEatingWhileFull()) -> {
                false
            }

            else -> {
                if (!world.isRemote && consumeSlice(world, pos, bites)) {
                    finishEating(world, pos, player, canTravel)
                }
                true
            }
        }
    }

    private fun finishEating(
        world: World,
        pos: BlockPos,
        player: EntityPlayer,
        canTravel: Boolean,
    ) {
        player.foodStats.addStats(2, SLICE_SATURATION)
        if (canTravel) {
            OoenAchievements.grant(player, OoenAchievement.END_CAKE)
            if (!BlockEndPortal.field_149948_a) {
                player.addPotionEffect(
                    PotionEffect(Potion.resistance.id, ARRIVAL_RESISTANCE_TICKS, 1)
                )
            }
            player.travelToDimension(1)
        } else if (player.dimension == 1 && world.getBlock(pos) === this) {
            world.scheduleBlockUpdate(pos.x, pos.y, pos.z, this, END_REFILL_TICKS)
        }
    }

    private fun consumeSlice(
        world: World,
        pos: BlockPos,
        bites: Int,
    ): Boolean =
        if (bites < LAST_SLICE_METADATA) {
            world.setBlockMetadataWithNotify(pos, bites + 1, 3)
        } else {
            world.setBlockToAir(pos)
        }
}
