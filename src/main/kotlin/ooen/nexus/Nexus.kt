package ooen.nexus

import cpw.mods.fml.common.Loader
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLInitializationEvent
import cpw.mods.fml.common.event.FMLPostInitializationEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.entity.EntityList
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import net.minecraftforge.fluids.FluidRegistry
import ooen.COMMON_DEPENDENCIES
import ooen.cribrum.SieveRecipes
import ooen.cribrum.TreeSeed
import ooen.fundamentum.BARREL_WITCH_WATER
import ooen.fundamentum.ExtraBarrelReaction
import ooen.fundamentum.extraBarrelReactions
import ooen.fundamentum.extraSummoningFluids
import ooen.materia.Tags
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
            "after:RedstoneArsenal;after:academy-craft;after:aura;after:arsmagica2;$COMMON_DEPENDENCIES",
)
object Nexus {
    @JvmStatic @Mod.InstanceFactory private fun modInstance(): Nexus = this

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        val dirt = MagicalDirt()
        GameRegistry.registerBlock(dirt, MagicalDirtItem::class.java, "magical_dirt")
        extraBarrelReactions.add(
            ExtraBarrelReaction(BARREL_WITCH_WATER, ItemStack(Blocks.dirt), ItemStack(dirt))
        )
        SieveRecipes.addRecipeResource("/ooen/nexus/mod_sieve_drops.json")
        if (Loader.isModLoaded(REDSTONE_ARSENAL)) FluxTools.register()
    }

    @Mod.EventHandler
    fun init(event: FMLInitializationEvent) {
        registerMaterialOres()
        if (Loader.isModLoaded(REDSTONE_ARSENAL)) FluxTools.registerRecipes()
    }

    @Mod.EventHandler
    fun postInit(event: FMLPostInitializationEvent) {
        if (Loader.isModLoaded(AE2_MOD_ID)) registerAe2Recipes()
        registerRubberSeeds()
        if (
            !Loader.isModLoaded("ThermalFoundation") || !FluidRegistry.isFluidRegistered(PYROTHEUM)
        ) {
            return
        }
        registerThermalDoll("freezing_doll", "Blizz", Items.snowball)
        registerThermalDoll("breezing_doll", "Blitz", "dustSaltpeter")
        registerThermalDoll("crushing_doll", "Basalz", "dustObsidian")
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

    private fun registerThermalDoll(id: String, mob: String, corner: Any) {
        // Thermal Foundation can register its mobs with global or mod-scoped entity names.
        val className = "cofh.thermalfoundation.entity.monster.Entity$mob"
        val entity =
            EntityList.classToStringMapping.entries.firstOrNull { it.key.name == className }?.value
                ?: return
        Dolls.registerSummoning("ooen_nexus", id, PYROTHEUM, entity, corner)
        extraSummoningFluids.add(PYROTHEUM)
    }
}
