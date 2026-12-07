package ooen.transmutatio

import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.eventhandler.Event.Result
import cpw.mods.fml.common.eventhandler.EventPriority
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.block.Block
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.util.MovingObjectPosition.MovingObjectType
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.common.config.Configuration
import net.minecraftforge.event.entity.player.FillBucketEvent
import net.minecraftforge.fluids.Fluid
import net.minecraftforge.fluids.FluidContainerRegistry
import net.minecraftforge.fluids.FluidRegistry
import net.minecraftforge.fluids.IFluidBlock
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.Tags
import ooen.core.COMMON_DEPENDENCIES
import ooen.core.SIEVE_NEI_HEIGHT
import ooen.core.concreteOreStacks
import ooen.core.registerNeiMetadata
import ooen.fundamentum.CompostBarrel
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.VanillaWood
import ooen.vessel.VesselAlchemy
import ooen.vessel.VesselItem
import ooen.vessel.WITCH_WATER_NAME

@Mod(
    modid = "ooen_transmutatio",
    name = "Opera Omnia Ex Nihilo: Transmutatio",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies =
        "required-after:ooen_fundamentum;required-after:ooen_malleus;$COMMON_DEPENDENCIES",
)
object Transmutatio {
    @Suppress("UnusedPrivateMember") // Forge invokes the instance factory reflectively.
    @JvmStatic
    @Mod.InstanceFactory
    private fun modInstance(): Transmutatio = this

    internal var crucibleRenderType = 0
        private set

    private lateinit var endCake: Block
    private lateinit var witchWater: WitchWaterBlock
    private lateinit var witchWaterBucket: Item
    internal var fabricaeFluidGenerators = false
        private set

    private var fluidBuckets = emptyMap<Block, Item>()

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        if (event.side.isClient) {
            crucibleRenderType = CrucibleRenderer.register()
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

        val config = Configuration(event.suggestedConfigurationFile)
        val allowEatingWhileFull =
            config.getBoolean(
                "allowEndCakeEatingWhileFull",
                "endCake",
                false,
                "Allow players to use the End Cake even when their hunger bar is full.",
            )
        fabricaeFluidGenerators =
            config.getBoolean(
                "fabricaeFluidGenerators",
                "witchWater",
                false,
                "Use the Fabricae Ex Nihilo rock and soil tables when witch water meets lava or water.",
            )
        if (config.hasChanged()) config.save()
        endCake = EndCake(allowEatingWhileFull).setCreativeTab(Fundamentum.creativeTab)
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
        GameRegistry.addShapedRecipe(
            ItemStack(barrel),
            "S S",
            "S S",
            "SLS",
            'S',
            Blocks.stone,
            'L',
            ItemStack(Blocks.stone_slab),
        )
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
            GameRegistry.addRecipe(
                ShapedOreRecipe(
                    ItemStack(crucible),
                    "L L",
                    "LSL",
                    "T T",
                    'L',
                    ItemStack(wood.log, 1, wood.logMetadata),
                    'S',
                    ItemStack(Blocks.wooden_slab, 1, wood.metadata),
                    'T',
                    "stickWood",
                )
            )
        }
        GameRegistry.addRecipe(
            ShapedOreRecipe(
                ItemStack(oakCrucible),
                "L L",
                "LSL",
                "T T",
                'L',
                "logWood",
                'S',
                "slabWood",
                'T',
                "stickWood",
            )
        )
    }

    private fun registerPorcelainCrucible(fluid: Fluid) {
        val porcelain = ingredient("porcelain_clay")
        val unfired = ingredient("unfired_crucible")
        val fired = Crucible(null).setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerBlock(fired, VesselItem::class.java, "fired_crucible")
        GameRegistry.addShapelessRecipe(
            ItemStack(porcelain),
            Items.clay_ball,
            ItemStack(Items.dye, 1, 15),
        )
        GameRegistry.addShapedRecipe(ItemStack(unfired), "P P", "P P", "PPP", 'P', porcelain)
        GameRegistry.addSmelting(unfired, ItemStack(fired), PORCELAIN_SMELTING_XP)
        registerPorcelainBuckets(porcelain, fluid)
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun loadRecipes(event: FMLLoadCompleteEvent) {
        VesselAlchemy.load()
        CrucibleInputs.load()
        CrucibleHeat.load()
        WitchWaterContact.load()
        val crystal = concreteOreStacks("endCrystal").firstOrNull()
        GameRegistry.addShapedRecipe(
            ItemStack(endCake),
            "ECE",
            "EKE",
            "ECE",
            'E',
            Items.ender_eye,
            'K',
            Items.cake,
            'C',
            crystal ?: ItemStack(Items.ghast_tear),
        )
        GameRegistry.addShapedRecipe(
            ItemStack(endCake),
            "EEE",
            "KAK",
            "EEE",
            'E',
            Items.ender_eye,
            'K',
            Items.cake,
            'A',
            Items.golden_apple,
        )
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
        val hit = event.target?.takeIf { it.typeOfHit == MovingObjectType.BLOCK } ?: return
        val world = event.world
        val x = hit.blockX
        val y = hit.blockY
        val z = hit.blockZ
        val block = world.getBlock(x, y, z)
        val bucket = fluidBuckets[block] ?: return
        val canDrain = (block as? IFluidBlock)?.canDrain(world, x, y, z) == true
        val player = event.entityPlayer
        val canEdit =
            canDrain &&
                world.canMineBlock(player, x, y, z) &&
                player.canPlayerEdit(x, y, z, hit.sideHit, event.current)
        if (!canEdit) return
        if (world.isRemote || player.capabilities.isCreativeMode || world.setBlockToAir(x, y, z)) {
            event.result = ItemStack(bucket)
            event.setResult(Result.ALLOW)
        } else {
            event.isCanceled = true
        }
    }

    private fun ingredient(id: String): Item =
        Item()
            .setUnlocalizedName("ooen.$id")
            .setTextureName("ooen_transmutatio:$id")
            .setCreativeTab(Fundamentum.creativeTab)
            .also { GameRegistry.registerItem(it, id) }
}
