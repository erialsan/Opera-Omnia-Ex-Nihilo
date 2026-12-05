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
import net.minecraftforge.common.config.Configuration
import net.minecraftforge.fluids.FluidRegistry
import ooen.COMMON_DEPENDENCIES
import ooen.Tags
import ooen.cribrum.SieveRecipes
import ooen.cribrum.TreeSeed
import ooen.fundamentum.BarrelReactions
import ooen.fundamentum.PlantInputs
import ooen.malleus.CrushingRecipes
import ooen.transmutatio.CrucibleHeat
import ooen.transmutatio.CrucibleInputs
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
)
object Nexus {
    private var replaceMachineCrushingRecipes = true

    @Suppress("UnusedPrivateMember") // Forge invokes the instance factory reflectively.
    @JvmStatic
    @Mod.InstanceFactory
    private fun modInstance(): Nexus = this

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        val config = Configuration(event.suggestedConfigurationFile)
        replaceMachineCrushingRecipes =
            config.getBoolean(
                "replaceMachineCrushingRecipes",
                "compatibility",
                true,
                "Replace conflicting machine recipes with the OOEN crushing chain.",
            )
        if (config.hasChanged()) config.save()
        registerRecipeResources()
        FMLInterModComms.sendMessage("Waila", "register", "ooen.nexus.WailaTooltips.register")
        if (Loader.isModLoaded(REDSTONE_ARSENAL)) FluxTools.register()
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun init(event: FMLInitializationEvent) {
        registerMaterialOres()
        if (Loader.isModLoaded("chisel")) registerChiselVariations()
        if (Loader.isModLoaded("TConstruct")) registerTinkersHarvestModifiers()
        if (Loader.isModLoaded(REDSTONE_ARSENAL)) FluxTools.registerRecipes()
        if (Loader.isModLoaded("AWWayofTime")) registerBloodMagicFeatures()
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun postInit(event: FMLPostInitializationEvent) {
        if (Loader.isModLoaded(AE2_MOD_ID)) registerAe2Recipes()
        if (Loader.isModLoaded("Botania")) registerBotaniaTools()
        registerRubberSeeds()
        registerFoodPlusSeeds()
        registerOtherWoodBarrels()
        registerThaumcraftFeatures()
        if (Loader.isModLoaded("Forestry")) registerForestryRecipes()
        registerMagicBeeRecipes()
        if (Loader.isModLoaded("Thaumcraft")) registerThaumcraftResearch()
        registerWitcherySummoning()
        if (!Loader.isModLoaded("ThermalFoundation")) return
        registerThermalDoll("freezing_doll", "Blizz", Items.snowball, supportsWater = true)
        if (FluidRegistry.isFluidRegistered(PYROTHEUM)) {
            registerThermalDoll("breezing_doll", "Blitz", "dustSaltpeter")
            registerThermalDoll("crushing_doll", "Basalz", "dustObsidian")
        }
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun loadRecipes(event: FMLLoadCompleteEvent) {
        if (Loader.isModLoaded("TConstruct")) registerSmelteryRecipes()
        if (Loader.isModLoaded("TSteelworks")) registerHighOvenRecipes()
        if (Loader.isModLoaded("ThermalExpansion")) registerThermalHiveRecipes()
        registerMachineCrushingRecipes(replaceMachineCrushingRecipes)
    }

    internal fun registerRecipeResources() {
        SieveRecipes.addRecipeResource("/ooen/nexus/sieve_drops.json")
        CrushingRecipes.addRecipeResource("/ooen/nexus/crushing_recipes.json")
        BarrelReactions.addRecipeResource("/ooen/nexus/barrel_reactions.json")
        PlantInputs.addRecipeResource("/ooen/nexus/plant_inputs.json")
        CrucibleHeat.addRecipeResource("/ooen/nexus/crucible_heat_sources.json")
        CrucibleInputs.addMetalFluidAliases("/ooen/nexus/molten_fluid_aliases.json")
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
        SieveRecipes.addRecipeResource("/ooen/nexus/rubber_seeds.json")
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
