package ooen.vita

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
import ooen.tool.ToolTier

internal class WateringCan(tier: ToolTier) : ItemFluidContainer(0, BUCKET_VOLUME shl tier.ordinal) {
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
        val x = hit.blockX
        val y = hit.blockY
        val z = hit.blockZ
        val block = world.getBlock(x, y, z)
        val isWater = block == Blocks.water || block == Blocks.flowing_water
        if (isWater && world.getBlockMetadata(x, y, z) == 0) {
            fillFromSource(action, x, y, z)
        } else {
            waterPlants(action, hit, block == Blocks.farmland)
        }
    }

    private fun fillFromSource(
        action: WateringAction,
        x: Int,
        y: Int,
        z: Int,
    ) {
        val water = FluidStack(FluidRegistry.WATER, BUCKET_VOLUME)
        val canFill = action.canEdit(x, y, z) && fill(action.stack, water, false) > 0
        if (
            canFill &&
                (action.player.capabilities.isCreativeMode || action.world.setBlockToAir(x, y, z))
        ) {
            fill(action.stack, water, true)
        }
    }

    private fun waterPlants(
        action: WateringAction,
        hit: MovingObjectPosition,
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
        val x = hit.blockX
        val y = hit.blockY
        val z = hit.blockZ
        val plantY = if (hitFarmland) y + 1 else y
        var watered = false
        for (targetX in x - radius..x + radius) {
            for (targetZ in z - radius..z + radius) {
                if (action.waterColumn(targetX, plantY, targetZ)) watered = true
            }
        }
        if (watered) {
            lastWateringTick[player] = tick
            if (!player.capabilities.isCreativeMode) drain(action.stack, WATER_PER_USE, true)
            action.world.func_147487_a(
                "splash",
                x + 0.5,
                y + 1.0,
                z + 0.5,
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
        fun canEdit(
            x: Int,
            y: Int,
            z: Int,
        ): Boolean = world.canMineBlock(player, x, y, z) && player.canPlayerEdit(x, y, z, 1, stack)

        fun waterColumn(
            x: Int,
            y: Int,
            z: Int,
        ): Boolean {
            if (!world.blockExists(x, y, z)) return false
            val soilY = y - 1
            val farmland = world.getBlock(x, soilY, z) == Blocks.farmland && canEdit(x, soilY, z)
            if (farmland && world.getBlockMetadata(x, soilY, z) < MAX_FARMLAND_MOISTURE) {
                world.setBlockMetadataWithNotify(x, soilY, z, MAX_FARMLAND_MOISTURE, 2)
            }
            return waterPlant(x, y, z) || farmland
        }

        private fun waterPlant(
            x: Int,
            y: Int,
            z: Int,
        ): Boolean {
            val plant = world.getBlock(x, y, z)
            if (!plant.tickRandomly || (plant !is IPlantable && plant != Blocks.cocoa)) return false
            var growthY = y
            if (plant == Blocks.reeds || plant == Blocks.cactus) {
                while (world.getBlock(x, growthY + 1, z) == plant) growthY++
            }
            val canGrow = canEdit(x, growthY, z)
            if (canGrow) plant.updateTick(world, x, growthY, z, world.rand)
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
