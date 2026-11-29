package ooen.industria

import cpw.mods.fml.common.Loader
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import ooen.COMMON_DEPENDENCIES
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.VanillaWood
import ooen.materia.Tags

@Mod(
    modid = "ooen_industria",
    name = "Opera Omnia Ex Nihilo: Industria",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies =
        "required-after:ooen_cribrum;required-after:modularui2@[2.4.4-1.7.10,);after:CoFHCore;$COMMON_DEPENDENCIES",
)
object Industria {
    @JvmStatic @Mod.InstanceFactory private fun modInstance(): Industria = this

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        if (!Loader.isModLoaded("CoFHCore")) return
        val sieve = AutoSieve().setCreativeTab(Fundamentum.creativeTab)
        GameRegistry.registerBlock(sieve, "auto_sieve")
        GameRegistry.registerTileEntity(AutoSieveTile::class.java, "ooen_industria:auto_sieve")
        if (event.side.isClient) AutoSieveRenderer.register(sieve)
        for (wood in VanillaWood.entries) {
            val manual = GameRegistry.findBlock("ooen_cribrum", "sieve${wood.suffix}") ?: continue
            GameRegistry.addShapedRecipe(
                ItemStack(sieve),
                "IRI",
                "ISI",
                "IHI",
                'I',
                Items.iron_ingot,
                'R',
                Items.redstone,
                'S',
                manual,
                'H',
                Blocks.hopper,
            )
        }
    }
}
