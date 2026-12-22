package ooen.vita

import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLInitializationEvent
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.BlockDispenser
import net.minecraft.dispenser.BehaviorDefaultDispenseItem
import net.minecraft.dispenser.IBlockSource
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.Tags
import ooen.core.COMMON_DEPENDENCIES
import ooen.core.OoenConfigRegistry
import ooen.core.netheriteIngots
import ooen.fundamentum.Fundamentum
import ooen.tool.ToolTier

private const val DISPENSER_FACING_MASK = 0b111

@Mod(
    modid = "ooen_vita",
    name = "Opera Omnia Ex Nihilo: Vita",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies =
        "required-after:ooen_fundamentum;required-after:ooen_transmutatio;$COMMON_DEPENDENCIES",
    guiFactory = "ooen.vita.VitaGuiFactory",
)
object Vita {
    @Suppress("UnusedPrivateMember") // Forge invokes the instance factory reflectively.
    @JvmStatic
    @Mod.InstanceFactory
    private fun modInstance(): Vita = this

    private val wateringCans = ToolTier.entries.associateWith(::WateringCan)
    private val baits = BaitType.entries.associateWith(::AnimalBait)

    internal fun starterWateringCan(): ItemStack {
        val can = wateringCans.getValue(ToolTier.WOOD)
        return ItemStack(can).also {
            can.fill(it, FluidStack(FluidRegistry.WATER, can.getCapacity(it)), true)
        }
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        OoenConfigRegistry.register("vita", VitaConfig::class.java)
        Dolls.register()
        GameRegistry.registerTileEntity(BaitSpawner::class.java, "ooen_vita:bait")
        for ((type, bait) in baits) {
            GameRegistry.registerBlock(bait, type.id)
            BlockDispenser.dispenseBehaviorRegistry.putObject(
                Item.getItemFromBlock(bait),
                object : BehaviorDefaultDispenseItem() {
                    override fun dispenseStack(
                        source: IBlockSource,
                        stack: ItemStack,
                    ): ItemStack {
                        val facing =
                            ForgeDirection.getOrientation(
                                source.blockMetadata and DISPENSER_FACING_MASK
                            )
                        val x = source.xInt + facing.offsetX
                        val y = source.yInt + facing.offsetY
                        val z = source.zInt + facing.offsetZ
                        val world = source.world
                        if (
                            world.canPlaceEntityOnSide(
                                bait,
                                x,
                                y,
                                z,
                                false,
                                facing.ordinal,
                                null,
                                stack,
                            ) && world.setBlock(x, y, z, bait)
                        ) {
                            stack.stackSize--
                        }
                        return stack
                    }
                },
            )
        }
        for ((tier, can) in wateringCans) {
            GameRegistry.registerItem(can, "${tier.idPrefix}_watering_can")
            if (tier.material != null) can.setCreativeTab(Fundamentum.creativeTab)
        }
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun registerRecipes(event: FMLInitializationEvent) {
        for ((tier, can) in wateringCans) {
            val material = tier.material ?: continue
            GameRegistry.addRecipe(
                ShapedOreRecipe(
                    ItemStack(can),
                    "M  ",
                    "MMS",
                    " MM",
                    'M',
                    material,
                    'S',
                    "stickWood",
                )
            )
        }
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun enableAvailableItems(event: FMLLoadCompleteEvent) {
        BaitType.loadCustomizations()
        Dolls.loadCustomizations()
        for ((type, bait) in baits) {
            if (!type.isAvailable()) continue
            bait.setCreativeTab(Fundamentum.creativeTab)
            type.registerRecipe(bait)
        }
        if (netheriteIngots().isNotEmpty()) {
            wateringCans.getValue(ToolTier.NETHERITE).setCreativeTab(Fundamentum.creativeTab)
        }
    }
}
