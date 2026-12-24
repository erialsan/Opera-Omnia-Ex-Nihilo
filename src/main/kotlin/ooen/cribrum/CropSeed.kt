package ooen.cribrum

import com.gtnewhorizon.gtnhlib.blockpos.BlockPos
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.world.IBlockAccess
import net.minecraft.world.World
import net.minecraftforge.common.EnumPlantType
import net.minecraftforge.common.IPlantable
import net.minecraftforge.common.util.ForgeDirection
import ooen.core.getBlock
import ooen.core.isAirBlock
import ooen.core.setBlock
import ooen.fundamentum.Fundamentum

internal class CropSeed(private val crop: Crop) : Item(), IPlantable {
    enum class Crop(
        val id: String,
        val plant: Block,
        val soilType: EnumPlantType,
    ) {
        CACTUS("cactus_seeds", Blocks.cactus, EnumPlantType.Desert),
        SUGARCANE("sugarcane_seeds", Blocks.reeds, EnumPlantType.Beach),
        CARROT("carrot_seeds", Blocks.carrots, EnumPlantType.Crop),
        POTATO("potato_seeds", Blocks.potatoes, EnumPlantType.Crop),
    }

    init {
        setUnlocalizedName("ooen.${crop.id}")
        setTextureName("ooen_cribrum:${crop.id}")
        setCreativeTab(Fundamentum.creativeTab)
    }

    override fun getPlantType(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ) = crop.soilType

    override fun getPlant(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ) = crop.plant

    override fun getPlantMetadata(
        world: IBlockAccess,
        x: Int,
        y: Int,
        z: Int,
    ) = 0

    override fun onItemUse(
        stack: ItemStack,
        player: EntityPlayer,
        world: World,
        x: Int,
        y: Int,
        z: Int,
        side: Int,
        hitX: Float,
        hitY: Float,
        hitZ: Float,
    ): Boolean {
        val up = ForgeDirection.UP
        val soil = BlockPos(x, y, z)
        val plant = soil.up()
        val validPlacement =
            side == up.ordinal && stack.stackSize > 0 && plant.y in 1..<world.height
        if (!validPlacement || !world.isAirBlock(plant)) return false

        val canPlant =
            canEditPlantingColumn(world, soil, player, stack) &&
                world.getBlock(soil).canSustainPlant(world, soil.x, soil.y, soil.z, up, this) &&
                crop.plant.canBlockStay(world, plant.x, plant.y, plant.z)
        return when {
            !canPlant -> {
                false
            }

            world.isRemote -> {
                true
            }

            else -> {
                val planted = world.setBlock(plant, crop.plant, 0, 3)
                if (planted && !player.capabilities.isCreativeMode) stack.stackSize--
                planted
            }
        }
    }
}
