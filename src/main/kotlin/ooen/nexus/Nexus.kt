package ooen.nexus

import cpw.mods.fml.common.Loader
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLPostInitializationEvent
import net.minecraft.entity.EntityList
import net.minecraft.init.Items
import net.minecraftforge.fluids.FluidRegistry
import ooen.COMMON_DEPENDENCIES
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
        "required-after:ooen_vita;required-after:ooen_cribrum;after:ThermalFoundation;after:appliedenergistics2;$COMMON_DEPENDENCIES",
)
object Nexus {
    @JvmStatic @Mod.InstanceFactory private fun modInstance(): Nexus = this

    @Mod.EventHandler
    fun postInit(event: FMLPostInitializationEvent) {
        if (Loader.isModLoaded(AE2_MOD_ID)) registerAe2Recipes()
        if (
            !Loader.isModLoaded("ThermalFoundation") || !FluidRegistry.isFluidRegistered(PYROTHEUM)
        ) {
            return
        }
        registerThermalDoll("freezing_doll", "Blizz", Items.snowball)
        registerThermalDoll("breezing_doll", "Blitz", "dustSaltpeter")
        registerThermalDoll("crushing_doll", "Basalz", "dustObsidian")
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
