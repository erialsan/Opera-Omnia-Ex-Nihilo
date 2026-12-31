package ooen.transmutatio

import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.registry.GameRegistry
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.block.Block
import net.minecraft.block.material.Material
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemBucket
import net.minecraft.item.ItemStack
import net.minecraft.util.IIcon
import net.minecraftforge.event.entity.player.PlayerInteractEvent
import net.minecraftforge.fluids.BlockFluidClassic
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidRegistry
import ooen.fundamentum.Fundamentum
import ooen.vessel.BLOOD_FLUID_NAME
import ooen.vessel.BRINE_FLUID_NAME
import ooen.vessel.exchangeBucket

internal object SaltBottle : Item() {
    init {
        setUnlocalizedName("ooen.salt_bottle")
        setTextureName("ooen_transmutatio:salt_bottle")
        setContainerItem(Items.glass_bottle)
        setCreativeTab(Fundamentum.creativeTab)
    }

    @SubscribeEvent
    fun collect(event: PlayerInteractEvent) {
        if (!TransmutatioConfig.crucible.enableSaltBottle) return
        val player = event.entityPlayer
        val held = player.currentEquippedItem ?: return
        val world = event.world
        val (x, y, z) = Triple(event.x, event.y, event.z)
        val harvestingSalt =
            event.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK &&
                event.face >= 0 &&
                held.item === Items.glass_bottle
        if (!harvestingSalt || world.getBlock(x, y, z) !== Blocks.sand) return
        if (
            world.canMineBlock(player, x, y, z) && player.canPlayerEdit(x, y, z, event.face, held)
        ) {
            if (!world.isRemote) player.exchangeBucket(held, ItemStack(this))
            event.isCanceled = true
        }
    }
}

internal class FabricaeFluidBlock(
    val fluidType: Fluid,
    private val texture: String,
) : BlockFluidClassic(fluidType, Material.water) {
    private lateinit var flowIcon: IIcon

    init {
        setBlockName("ooen.$texture")
    }

    @SideOnly(Side.CLIENT)
    override fun registerBlockIcons(register: IIconRegister) {
        blockIcon = register.registerIcon("ooen_transmutatio:${texture}_still")
        flowIcon = register.registerIcon("ooen_transmutatio:${texture}_flow")
        fluidType.setIcons(blockIcon, flowIcon)
    }

    @SideOnly(Side.CLIENT)
    override fun getIcon(
        side: Int,
        metadata: Int,
    ): IIcon = if (side < 2) blockIcon else flowIcon
}

internal fun registerFabricaeFluids(): Map<Block, Item> {
    GameRegistry.registerItem(SaltBottle, "salt_bottle")
    return mapOf(
        registerFluid("blood", BLOOD_FLUID_NAME),
        registerFluid("brine", BRINE_FLUID_NAME),
    )
}

private fun registerFluid(
    id: String,
    fluidName: String,
): Pair<Block, Item> {
    val fluid = Fluid(fluidName).setUnlocalizedName("ooen.$id")
    FluidRegistry.registerFluid(fluid)
    val block = FabricaeFluidBlock(fluid, id)
    GameRegistry.registerBlock(block, null, id)
    val bucketId = "${id}_bucket"
    val bucket =
        ItemBucket(block)
            .setUnlocalizedName("ooen.$bucketId")
            .setTextureName("ooen_transmutatio:$bucketId")
            .setCreativeTab(Fundamentum.creativeTab)
            .setContainerItem(Items.bucket)
    GameRegistry.registerItem(bucket, bucketId)
    FluidContainerRegistry.registerFluidContainer(fluid, ItemStack(bucket), ItemStack(Items.bucket))
    return block to bucket
}
