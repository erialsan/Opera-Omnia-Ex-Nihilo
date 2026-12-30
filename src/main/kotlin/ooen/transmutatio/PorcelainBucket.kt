package ooen.transmutatio

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import cpw.mods.fml.common.eventhandler.Event.Result
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.passive.EntityCow
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemBucket
import net.minecraft.item.ItemBucketMilk
import net.minecraft.item.ItemStack
import net.minecraft.util.MovingObjectPosition
import net.minecraft.util.MovingObjectPosition.MovingObjectType
import net.minecraft.world.World
import net.minecraftforge.event.entity.player.FillBucketEvent
import net.minecraftforge.fluids.*
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.getBlock
import ooen.core.getBlockMetadata
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.MILK_FLUID_NAME
import ooen.vessel.EmptyBucketItem
import ooen.vessel.WITCH_WATER_NAME
import ooen.vessel.exchangeBucket
import ooen.vessel.placeBucketLiquid

private const val PORCELAIN_LAVA_BUCKET_BURN_TICKS = 20_000
internal const val PORCELAIN_SMELTING_XP = 0.1f

internal fun registerPorcelainBuckets(witchWater: Fluid) {
    registerBucket(Item(), "unfired_porcelain_bucket", "unfired_bucket")
    val bucket = PorcelainBucket(Blocks.air)
    registerBucket(bucket.setMaxStackSize(16), "porcelain_bucket", "clay_bucket_base")
    bucket.milk = registerBucket(PorcelainMilkBucket(bucket), "porcelain_milk_bucket")
    FluidRegistry.getFluid(MILK_FLUID_NAME)?.let { milk ->
        check(
            FluidContainerRegistry.registerFluidContainer(
                milk,
                ItemStack(bucket.milk),
                ItemStack(bucket),
            )
        )
    }

    fun filled(
        id: String,
        block: Block,
        fluid: Fluid,
    ) {
        val breaks = fluid === FluidRegistry.LAVA
        val item = PorcelainBucket(block, if (breaks) null else bucket)
        if (!breaks) item.setContainerItem(bucket)
        registerBucket(item, id)
        // Forge 1.7.10 keys the fill mapping by item and metadata, ignoring stack size.
        val remainder = ItemStack(bucket, if (breaks) 0 else 1)
        check(FluidContainerRegistry.registerFluidContainer(fluid, ItemStack(item), remainder))
        if (breaks) {
            GameRegistry.registerFuelHandler {
                if (it?.item === item) PORCELAIN_LAVA_BUCKET_BURN_TICKS else 0
            }
        }
    }

    filled("porcelain_water_bucket", Blocks.flowing_water, FluidRegistry.WATER)
    filled("porcelain_lava_bucket", Blocks.flowing_lava, FluidRegistry.LAVA)
    filled("porcelain_witch_water_bucket", witchWater.block, witchWater)
}

private fun registerBucket(
    item: Item,
    id: String,
    texture: String = id,
): Item =
    item
        .setUnlocalizedName("ooen.$id")
        .setTextureName("ooen_transmutatio:$texture")
        .setCreativeTab(Fundamentum.creativeTab)
        .also { GameRegistry.registerItem(it, id) }

internal class PorcelainBucket(
    private val liquid: Block,
    private val remainder: Item? = null,
) : ItemBucket(liquid), EmptyBucketItem {
    override val isEmpty: Boolean
        get() = liquid === Blocks.air

    lateinit var milk: Item

    fun fillBucket(event: FillBucketEvent) {
        if (event.getResult() == Result.ALLOW) return
        val filled = if (event.getResult() == Result.DEFAULT) pickUp(event) else null
        if (filled == null) {
            event.isCanceled = true
            return
        }
        event.result = filled
        event.setResult(Result.ALLOW)
    }

    private fun pickUp(event: FillBucketEvent): ItemStack? {
        val hit = event.target?.takeIf { it.typeOfHit == MovingObjectType.BLOCK } ?: return null
        val fluid = liquidSource(event, hit) ?: return null
        val filled =
            FluidContainerRegistry.fillFluidContainer(
                FluidStack(fluid, BUCKET_VOLUME),
                event.current,
            ) ?: return null
        val taken =
            event.world.isRemote ||
                event.entityPlayer.capabilities.isCreativeMode ||
                event.world.setBlockToAir(hit.blockX, hit.blockY, hit.blockZ)
        if (!taken) return null
        if (!event.world.isRemote && fluid.name == WITCH_WATER_NAME) {
            OoenAchievements.grant(event.entityPlayer, OoenAchievement.WITCH_WATER)
        }
        return filled
    }

    private fun liquidSource(
        event: FillBucketEvent,
        hit: MovingObjectPosition,
    ): Fluid? {
        val world = event.world
        val player = event.entityPlayer
        val x = hit.blockX
        val y = hit.blockY
        val z = hit.blockZ
        val canEdit =
            world.canMineBlock(player, x, y, z) &&
                player.canPlayerEdit(x, y, z, hit.sideHit, event.current)
        if (!canEdit) return null
        val block = world.getBlock(x, y, z)
        val fluid =
            when (block) {
                Blocks.water,
                Blocks.flowing_water -> FluidRegistry.WATER

                Blocks.lava,
                Blocks.flowing_lava -> FluidRegistry.LAVA

                is IFluidBlock -> block.fluid

                else -> null
            }
        return fluid?.takeIf {
            world.getBlockMetadata(x, y, z) == 0 &&
                (block !is IFluidBlock || block.canDrain(world, x, y, z))
        }
    }

    override fun onItemRightClick(
        stack: ItemStack,
        world: World,
        player: EntityPlayer,
    ): ItemStack {
        val result = super.onItemRightClick(stack, world, player)
        if (isEmpty || result.item !== Items.bucket) return result
        return remainder?.let(::ItemStack) ?: stack.apply { stackSize-- }
    }

    override fun tryPlaceContainedLiquid(
        world: World,
        x: Int,
        y: Int,
        z: Int,
    ): Boolean {
        if (isEmpty || y !in 0..<world.height || !world.blockExists(x, y, z)) return false
        if (liquid === Blocks.flowing_water && world.provider.isHellWorld) {
            return super.tryPlaceContainedLiquid(world, x, y, z)
        }
        val pos = BlockPos(x, y, z)
        val target = world.getBlock(pos)
        return when {
            target.material.isSolid -> false
            target.material === liquid.material && world.getBlockMetadata(pos) == 0 -> false
            else -> world.placeBucketLiquid(pos, target, liquid)
        }
    }

    override fun itemInteractionForEntity(
        stack: ItemStack,
        player: EntityPlayer,
        target: EntityLivingBase,
    ): Boolean {
        if (!isEmpty || target !is EntityCow || player.capabilities.isCreativeMode) return false
        if (!player.worldObj.isRemote) {
            if (stack.stackSize == 1) {
                player.inventory.setInventorySlotContents(
                    player.inventory.currentItem,
                    ItemStack(milk),
                )
            } else {
                player.exchangeBucket(stack, milk)
            }
        }
        return true
    }
}

private class PorcelainMilkBucket(private val bucket: Item) : ItemBucketMilk() {
    init {
        setContainerItem(bucket)
    }

    override fun onEaten(
        stack: ItemStack,
        world: World,
        player: EntityPlayer,
    ): ItemStack {
        if (!world.isRemote) player.curePotionEffects(ItemStack(Items.milk_bucket))
        if (!player.capabilities.isCreativeMode && --stack.stackSize <= 0) return ItemStack(bucket)
        return stack
    }
}
