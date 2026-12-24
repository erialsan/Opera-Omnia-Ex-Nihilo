package ooen.nexus

import cpw.mods.fml.common.Loader
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLInitializationEvent
import cpw.mods.fml.common.event.FMLInterModComms
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPostInitializationEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.entity.EntityList
import net.minecraft.init.Items
import net.minecraftforge.fluids.FluidRegistry
import ooen.Tags
import ooen.client.OpenBlockRenderer
import ooen.core.COMMON_DEPENDENCIES
import ooen.core.OoenConfigRegistry
import ooen.core.data.DataDirectory
import ooen.cribrum.SieveRecipes
import ooen.cribrum.TreeSeed
import ooen.fundamentum.PlantInputs
import ooen.malleus.CrushingRecipes
import ooen.transmutatio.CrucibleHeat
import ooen.transmutatio.CrucibleInputs
import ooen.vessel.VesselAlchemy
import ooen.vita.Dolls

private const val PYROTHEUM = "pyrotheum"

@Mod(
    modid = "ooen_nexus",
    name = "Opera Omnia Ex Nihilo: Nexus",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies =
        "required-after:ooen_vita;required-after:ooen_cribrum;after:ThermalFoundation;" +
            "after:appliedenergistics2;after:IC2;after:MineFactoryReloaded;" +
            "after:RedstoneArsenal;after:academy-craft;after:aura;after:arsmagica2;" +
            "after:Thaumcraft;after:witchery;after:BiomesOPlenty;" +
            "after:FoodPlus;after:Botania;after:AWWayofTime;after:TConstruct;after:MagicBees;" +
            "after:etfuturum;after:chisel;after:BigReactors;after:TSteelworks;after:Forestry;" +
            "after:integrateddynamics;after:ThermalExpansion;after:EnderIO;after:Mekanism;" +
            "after:ImmersiveEngineering;after:ExtraBees;" +
            COMMON_DEPENDENCIES,
    guiFactory = "ooen.nexus.NexusGuiFactory",
)
object Nexus {
    @Suppress("UnusedPrivateMember") // Forge invokes the instance factory reflectively.
    @JvmStatic
    @Mod.InstanceFactory
    private fun modInstance(): Nexus = this

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        OoenConfigRegistry.register("nexus", NexusConfig::class.java)
        if (event.side.isClient) OpenBlockRenderer.registerModels("ooen_nexus")
        registerRecipeResources()
        FMLInterModComms.sendMessage("Waila", "register", "ooen.nexus.WailaTooltips.register")
        if (NexusConfig.enableRedstoneArsenal && Loader.isModLoaded(REDSTONE_ARSENAL)) {
            FluxTools.register()
        }
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun init(event: FMLInitializationEvent) {
        registerMaterialOres()
        if (NexusConfig.enableChisel && Loader.isModLoaded("chisel")) registerChiselVariations()
        if (NexusConfig.enableTinkers && Loader.isModLoaded("TConstruct")) {
            registerTinkersHarvestModifiers()
        }
        if (NexusConfig.enableRedstoneArsenal && Loader.isModLoaded(REDSTONE_ARSENAL)) {
            FluxTools.registerRecipes()
        }
        if (NexusConfig.enableBloodMagic && Loader.isModLoaded("AWWayofTime")) {
            registerBloodMagicFeatures()
        }
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun postInit(event: FMLPostInitializationEvent) {
        if (NexusConfig.enableAe2 && Loader.isModLoaded(AE2_MOD_ID)) registerAe2Recipes()
        if (NexusConfig.enableBotania && Loader.isModLoaded("Botania")) registerBotaniaTools()
        registerRubberSeeds()
        registerFoodPlusSeeds()
        registerOtherWoodBarrels()
        if (NexusConfig.enableForestry && Loader.isModLoaded("Forestry")) {
            registerForestryRecipes()
        }
        if (NexusConfig.enableThaumcraft && Loader.isModLoaded("Thaumcraft")) {
            registerThaumcraftFeatures()
            if (Loader.isModLoaded("MagicBees")) registerMagicBeeRecipes()
            registerThaumcraftResearch()
        }
        registerWitcherySummoning()
        if (!NexusConfig.enableThermal || !Loader.isModLoaded("ThermalFoundation")) return
        registerThermalDoll("freezing_doll", "Blizz", Items.snowball, supportsWater = true)
        if (FluidRegistry.isFluidRegistered(PYROTHEUM)) {
            registerThermalDoll("breezing_doll", "Blitz", "dustSaltpeter")
            registerThermalDoll("crushing_doll", "Basalz", "dustObsidian")
        }
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun loadRecipes(event: FMLLoadCompleteEvent) {
        if (NexusConfig.enableTinkers && Loader.isModLoaded("TConstruct")) registerSmelteryRecipes()
        if (NexusConfig.enableTinkers && Loader.isModLoaded("TSteelworks")) {
            registerHighOvenRecipes()
        }
        if (NexusConfig.enableThermal && Loader.isModLoaded("ThermalExpansion")) {
            registerThermalHiveRecipes()
        }
        if (NexusConfig.enableMachineCrushing) {
            registerMachineCrushingRecipes(NexusConfig.replaceMachineCrushingRecipes)
        }
    }

    internal fun registerRecipeResources() {
        SieveRecipes.addRecipeResource("/ooen/nexus/sieve_drops.json")
        SieveRecipes.addRecipeResource("/ooen/nexus/ae2_sieve_drops.json")
        SieveRecipes.addRecipeResource("/ooen/nexus/rubber_seeds.json")
        SieveRecipes.addRecipeResource("/ooen/nexus/food_plus_seeds.json")
        CrushingRecipes.addRecipeResource("/ooen/nexus/crushing_recipes.json")
        VesselAlchemy.addRecipeResource("/ooen/nexus/barrel_reactions.json")
        PlantInputs.addRecipeResource("/ooen/nexus/plant_inputs.json")
        CrucibleHeat.addRecipeResource("/ooen/nexus/crucible_heat_sources.json")
        CrucibleInputs.addMetalFluidAliases("/ooen/nexus/molten_fluid_aliases.json")
        DataDirectory.registerDefault(
            "registries/sieve/nexus_sieve_drops.json",
            "/ooen/nexus/sieve_drops.json",
        )
        DataDirectory.registerDefault(
            "registries/sieve/nexus_ae2_sieve_drops.json",
            "/ooen/nexus/ae2_sieve_drops.json",
        )
        DataDirectory.registerDefault(
            "registries/sieve/nexus_rubber_seeds.json",
            "/ooen/nexus/rubber_seeds.json",
        )
        DataDirectory.registerDefault(
            "registries/sieve/nexus_food_plus_seeds.json",
            "/ooen/nexus/food_plus_seeds.json",
        )
        DataDirectory.registerDefault(
            "registries/crushing/nexus_crushing.json",
            "/ooen/nexus/crushing_recipes.json",
        )
        DataDirectory.registerDefault(
            "registries/barrel_reactions/nexus_barrel_reactions.json",
            "/ooen/nexus/barrel_reactions.json",
        )
        DataDirectory.registerDefault(
            "registries/plant_inputs/nexus_plant_inputs.json",
            "/ooen/nexus/plant_inputs.json",
        )
        DataDirectory.registerDefault(
            "registries/crucible_heat/nexus_crucible_heat.json",
            "/ooen/nexus/crucible_heat_sources.json",
        )
        DataDirectory.registerDefault(
            "registries/molten_fluid_aliases/nexus_molten_fluid_aliases.json",
            "/ooen/nexus/molten_fluid_aliases.json",
        )
        DataDirectory.registerDefault(
            "registries/machine_crushing/machine_crushing.json",
            "/ooen/nexus/machine_crushing.json",
        )
    }

    private fun registerRubberSeeds() {
        val saplings =
            listOfNotNull(
                    GameRegistry.findBlock("IC2", "blockRubSapling"),
                    GameRegistry.findBlock("MineFactoryReloaded", "rubberwood.sapling"),
                )
                .distinct()
        if (saplings.isEmpty()) return
        GameRegistry.registerItem(
            TreeSeed("rubber_seeds", "ooen_nexus:rubber_seeds", saplings),
            "rubber_seeds",
        )
    }

    private fun registerThermalDoll(
        id: String,
        mob: String,
        corner: Any,
        supportsWater: Boolean = false,
    ) {
        // Thermal Foundation can register its mobs with global or mod-scoped entity names.
        val className = "cofh.thermalfoundation.entity.monster.Entity$mob"
        val entity =
            EntityList.classToStringMapping.entries.firstOrNull { it.key.name == className }?.value
                ?: return
        val fluid = if (supportsWater) "water" else PYROTHEUM
        val additional =
            if (supportsWater && FluidRegistry.isFluidRegistered(PYROTHEUM)) {
                setOf(PYROTHEUM)
            } else {
                emptySet()
            }
        Dolls.registerSummoning(
            id,
            additional + fluid,
            entity,
            corner,
            "ooen_nexus:$id",
        )
    }
}
