package ooen.vita

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import com.gtnewhorizon.gtnhlib.blockpos.IBlockPos
import com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatUtil
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.util.*
import net.minecraft.creativetab.CreativeTabs
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.EnumChatFormatting
import net.minecraft.util.MovingObjectPosition
import net.minecraft.util.MovingObjectPosition.MovingObjectType.BLOCK
import net.minecraft.util.StatCollector
import net.minecraft.world.World
import net.minecraft.world.WorldServer
import net.minecraftforge.common.IPlantable
import net.minecraftforge.fluids.FluidContainerRegistry.BUCKET_VOLUME
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.ItemFluidContainer
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.blockExists
import ooen.core.canMineBlock
import ooen.core.getBlock
import ooen.core.getBlockMetadata
import ooen.core.setBlockMetadataWithNotify
import ooen.core.setBlockToAir
import ooen.tool.ToolTier

internal class WateringCan(val tier: ToolTier) :
    ItemFluidContainer(0, BUCKET_VOLUME shl tier.ordinal) {
    private val radius = tier.ordinal

    init {
        val id = "${tier.idPrefix}_watering_can"
        setUnlocalizedName("ooen.$id")
        setTextureName("ooen_vita:$id")
        setMaxStackSize(1)
    }

    override fun fill(
        container: ItemStack,
        resource: FluidStack?,
        doFill: Boolean,
    ): Int =
        if (resource != null && resource.getFluid() == FluidRegistry.WATER && resource.amount > 0) {
            super.fill(container, resource, doFill)
        } else {
            0
        }

    override fun onItemRightClick(
        stack: ItemStack,
        world: World,
        player: EntityPlayer,
    ): ItemStack {
        if (world is WorldServer) {
            getMovingObjectPositionFromPlayer(world, player, true)
                ?.takeIf { it.typeOfHit == BLOCK }
                ?.let { useAt(WateringAction(world, player, stack), it) }
        }
        return stack
    }

    private fun useAt(
        action: WateringAction,
        hit: MovingObjectPosition,
    ) {
        val world = action.world
        val pos = BlockPos(hit.blockX, hit.blockY, hit.blockZ)
        val block = world.getBlock(pos)
        val isWater = block == Blocks.water || block == Blocks.flowing_water
        if (isWater && world.getBlockMetadata(pos) == 0) {
            fillFromSource(action, pos)
        } else {
            waterPlants(action, pos, block == Blocks.farmland)
        }
    }

    private fun fillFromSource(
        action: WateringAction,
        pos: IBlockPos,
    ) {
        val water = FluidStack(FluidRegistry.WATER, BUCKET_VOLUME)
        val canFill = action.canEdit(pos) && fill(action.stack, water, false) > 0
        if (
            canFill &&
                (action.player.capabilities.isCreativeMode || action.world.setBlockToAir(pos))
        ) {
            fill(action.stack, water, true)
        }
    }

    private fun waterPlants(
        action: WateringAction,
        hit: BlockPos,
        hitFarmland: Boolean,
    ) {
        val player = action.player
        val lastTick = lastWateringTick[player]
        val tick = player.ticksExisted
        if (
            waterAmount(action.stack) == 0 ||
                (lastTick != null && tick - lastTick < WATERING_INTERVAL)
        ) {
            return
        }
        val plantY = if (hitFarmland) hit.y + 1 else hit.y
        var watered = false
        for (target in
            BlockPos.getAllInBox(
                hit.x - radius,
                plantY,
                hit.z - radius,
                hit.x + radius,
                plantY,
                hit.z + radius,
            )) {
            if (action.waterColumn(target)) watered = true
        }
        if (watered) {
            lastWateringTick[player] = tick
            if (!player.capabilities.isCreativeMode) drain(action.stack, WATER_PER_USE, true)
            if (tier == ToolTier.EMERALD) {
                OoenAchievements.grant(player, OoenAchievement.EMERALD_WATERING_CAN)
            }
            action.world.func_147487_a(
                "splash",
                hit.x + 0.5,
                hit.y + 1.0,
                hit.z + 0.5,
                SPLASH_COUNT,
                SPLASH_HORIZONTAL_SPREAD,
                SPLASH_VERTICAL_SPREAD,
                SPLASH_HORIZONTAL_SPREAD,
                0.0,
            )
        }
    }

    private class WateringAction(
        val world: WorldServer,
        val player: EntityPlayer,
        val stack: ItemStack,
    ) {
        fun canEdit(pos: IBlockPos): Boolean =
            world.canMineBlock(player, pos) && player.canPlayerEdit(pos.x, pos.y, pos.z, 1, stack)

        fun waterColumn(pos: IBlockPos): Boolean {
            if (!world.blockExists(pos)) return false
            val soil = pos.down()
            val hydrated =
                world.getBlock(soil) == Blocks.farmland &&
                    canEdit(soil) &&
                    world.getBlockMetadata(soil) < MAX_FARMLAND_MOISTURE
            if (hydrated) {
                world.setBlockMetadataWithNotify(soil, MAX_FARMLAND_MOISTURE, 2)
            }
            return waterPlant(pos) || hydrated
        }

        private fun waterPlant(pos: IBlockPos): Boolean {
            val plant = world.getBlock(pos)
            if (!plant.tickRandomly || (plant !is IPlantable && plant != Blocks.cocoa)) return false
            var growth = pos.copy()
            if (plant == Blocks.reeds || plant == Blocks.cactus) {
                while (world.getBlock(growth.up()) == plant) growth = growth.up()
            }
            val canGrow = canEdit(growth)
            if (canGrow) plant.updateTick(world, growth.x, growth.y, growth.z, world.rand)
            return canGrow
        }
    }

    private fun waterAmount(stack: ItemStack): Int = getFluid(stack)?.amount ?: 0

    override fun showDurabilityBar(stack: ItemStack): Boolean = true

    override fun getDurabilityForDisplay(stack: ItemStack): Double =
        1.0 - waterAmount(stack).toDouble() / capacity

    @SideOnly(Side.CLIENT)
    override fun addInformation(
        stack: ItemStack,
        player: EntityPlayer,
        tooltip: MutableList<String>,
        advanced: Boolean,
    ) {
        val width = radius * 2 + 1
        tooltip.add(
            EnumChatFormatting.GRAY.toString() +
                StatCollector.translateToLocalFormatted(
                    "ooen.watering_can.water",
                    NumberFormatUtil.formatNumber(waterAmount(stack)),
                    NumberFormatUtil.formatFluid(capacity),
                )
        )
        tooltip.add(
            EnumChatFormatting.GRAY.toString() +
                StatCollector.translateToLocalFormatted("ooen.watering_can.area", width, width)
        )
    }

    @SideOnly(Side.CLIENT)
    override fun getSubItems(
        item: Item,
        tab: CreativeTabs?,
        items: MutableList<ItemStack>,
    ) {
        if (creativeTab != null) super.getSubItems(item, tab, items)
    }

    private companion object {
        val WATERING_INTERVAL: Int
            get() = VitaConfig.wateringCan.intervalTicks

        val WATER_PER_USE: Int
            get() = VitaConfig.wateringCan.waterPerUse

        const val MAX_FARMLAND_MOISTURE = 7
        const val SPLASH_COUNT = 5
        const val SPLASH_HORIZONTAL_SPREAD = 0.3
        const val SPLASH_VERTICAL_SPREAD = 0.2
        val lastWateringTick = WeakHashMap<EntityPlayer, Int>()
    }
}
