package ooen.transmutatio

import cpw.mods.fml.common.FMLCommonHandler
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.eventhandler.Event.Result
import cpw.mods.fml.common.eventhandler.EventPriority
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.entity.player.FillBucketEvent
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidRegistry
import ooen.Tags
import ooen.core.COMMON_DEPENDENCIES
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.OoenConfigRegistry
import ooen.core.SIEVE_NEI_HEIGHT
import ooen.core.VanillaWood
import ooen.core.registerNeiMetadata
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.Fundamentum
import ooen.vessel.VesselAlchemy
import ooen.vessel.VesselItem
import ooen.vessel.WITCH_WATER_NAME
import ooen.vessel.tryPickupFluidBucket

@Mod(
    modid = "ooen_transmutatio",
    name = "Opera Omnia Ex Nihilo: Transmutatio",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies =
        "required-after:ooen_fundamentum;required-after:ooen_malleus;$COMMON_DEPENDENCIES",
    guiFactory = "ooen.transmutatio.TransmutatioGuiFactory",
)
object Transmutatio {
    @Suppress("UnusedPrivateMember") // Forge invokes the instance factory reflectively.
    @JvmStatic
    @Mod.InstanceFactory
    private fun modInstance(): Transmutatio = this

    private lateinit var endCake: Block
    private lateinit var witchWater: WitchWaterBlock
    private lateinit var witchWaterBucket: Item
    internal val fabricaeFluidGenerators: Boolean
        get() = TransmutatioConfig.witchWater.fabricaeFluidGenerators

    private var fluidBuckets = emptyMap<Block, Item>()

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        OoenConfigRegistry.register("transmutatio", TransmutatioConfig::class.java)
        if (event.side.isClient) {
            CrucibleRenderer.register()
            registerNeiMetadata("ooen_transmutatio", "wooden_crucible", SIEVE_NEI_HEIGHT)
            registerNeiMetadata("ooen_transmutatio", "fired_crucible", SIEVE_NEI_HEIGHT)
            registerNeiMetadata("ooen_transmutatio", "crucible_heat", itemName = "minecraft:torch")
        }
        GameRegistry.registerTileEntity(CrucibleContents::class.java, "ooen_transmutatio:crucible")
        registerHardStone()

        val fluid = registerWitchWater()
        fluidBuckets = registerFabricaeFluids() + (witchWater to witchWaterBucket)
        MinecraftForge.EVENT_BUS.register(SaltBottle)
        MinecraftForge.EVENT_BUS.register(this)
        FMLCommonHandler.instance().bus().register(GlassBarrelAchievementEvents)

        endCake =
            EndCake { TransmutatioConfig.endCake.allowEatingWhileFull }
                .setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerBlock(endCake, "end_cake")

        registerBarrels()
        registerWoodenCrucibles()
        registerPorcelainCrucible(fluid)
    }

    private fun registerWitchWater(): Fluid {
        val fluid = Fluid(WITCH_WATER_NAME).setUnlocalizedName("ooen.witch_water")
        FluidRegistry.registerFluid(fluid)
        witchWater = WitchWaterBlock(fluid)
        GameRegistry.registerBlock(witchWater, null, "witch_water")
        witchWaterBucket =
            WitchWaterBucket(witchWater)
                .setUnlocalizedName("ooen.witch_water_bucket")
                .setTextureName("ooen_transmutatio:witch_water_bucket")
                .setCreativeTab(Fundamentum.creativeTab)
                .setContainerItem(Items.bucket)
        GameRegistry.registerItem(witchWaterBucket, "witch_water_bucket")
        FluidContainerRegistry.registerFluidContainer(
            fluid,
            ItemStack(witchWaterBucket),
            ItemStack(Items.bucket),
        )
        return fluid
    }

    private fun registerBarrels() {
        val barrel = CompostBarrel(null).setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerBlock(barrel, VesselItem::class.java, "stone_barrel")
        registerGlassBarrels()
    }

    private fun registerWoodenCrucibles() {
        val oakCrucible = Crucible(VanillaWood.OAK).setCreativeTab(Fundamentum.creativeTab)
        for (wood in VanillaWood.entries) {
            val crucible =
                if (wood == VanillaWood.OAK) {
                    oakCrucible
                } else {
                    Crucible(wood).setCreativeTab(Fundamentum.creativeTab)
                }
            GameRegistry.registerBlock(
                crucible,
                VesselItem::class.java,
                "wooden_crucible${wood.suffix}",
            )
        }
    }

    private fun registerPorcelainCrucible(fluid: Fluid) {
        ingredient("porcelain_clay")
        ingredient("unfired_crucible")
        val fired = Crucible(null).setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerBlock(fired, VesselItem::class.java, "fired_crucible")
        registerPorcelainBuckets(fluid)
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun loadRecipes(event: FMLLoadCompleteEvent) {
        VesselAlchemy.load()
        CrucibleInputs.load()
        CrucibleHeat.load()
        WitchWaterContact.load()
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    fun fillBucket(event: FillBucketEvent) {
        val porcelain = event.current.item as? PorcelainBucket
        if (porcelain?.isEmpty == true) {
            porcelain.fillBucket(event)
        } else if (event.current.item == Items.bucket && event.getResult() == Result.DEFAULT) {
            fillVesselBucket(event)
        }
    }

    private fun fillVesselBucket(event: FillBucketEvent) {
        val pickup =
            tryPickupFluidBucket(event) { block, _ -> fluidBuckets[block]?.let(::ItemStack) }
                ?: return
        if (!event.world.isRemote && pickup.block === witchWater) {
            OoenAchievements.grant(event.entityPlayer, OoenAchievement.WITCH_WATER)
        }
        event.result = pickup.filled
        event.setResult(Result.ALLOW)
    }

    private fun ingredient(id: String): Item =
        Item()
            .setUnlocalizedName("ooen.$id")
            .setTextureName("ooen_transmutatio:$id")
            .setCreativeTab(Fundamentum.creativeTab)
            .also { GameRegistry.registerItem(it, id) }
}
