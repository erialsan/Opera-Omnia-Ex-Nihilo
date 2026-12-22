package ooen.compressio

import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLLoadCompleteEvent
import cpw.mods.fml.common.event.FMLPreInitializationEvent
import cpw.mods.fml.common.registry.GameRegistry
import net.minecraft.item.ItemStack
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.oredict.ShapedOreRecipe
import ooen.Tags
import ooen.core.COMMON_DEPENDENCIES
import ooen.core.OoenConfigRegistry
import ooen.core.SIEVE_NEI_HEIGHT
import ooen.core.registerNeiMetadata
import ooen.cribrum.Sieve
import ooen.fundamentum.Fundamentum
import ooen.fundamentum.VanillaWood

@Mod(
    modid = "ooen_compressio",
    name = "Opera Omnia Ex Nihilo: Compressio",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies = "required-after:ooen_cribrum;after:*;$COMMON_DEPENDENCIES",
    guiFactory = "ooen.compressio.CompressioGuiFactory",
)
object Compressio {
    @Suppress("UnusedPrivateMember") // Forge invokes the instance factory reflectively.
    @JvmStatic
    @Mod.InstanceFactory
    private fun modInstance(): Compressio = this

    @Mod.EventHandler
    fun preInit(event: FMLPreInitializationEvent) {
        if (CompressioConfig.allowedMobs.isEmpty()) {
            CompressioConfig.allowedMobs = defaultCompressedMobs()
        }
        OoenConfigRegistry.register("compressio", CompressioConfig::class.java)
        MinecraftForge.EVENT_BUS.register(CompressedMobs())
        val mesh = requireNotNull(GameRegistry.findItem("ooen_cribrum", "string_mesh"))
        for (wood in VanillaWood.entries) {
            val sieve =
                Sieve(mesh, wood, CompressedBlocks::baseFor).setCreativeTab(Fundamentum.creativeTab)
            GameRegistry.registerBlock(sieve, "compressed_sieve${wood.suffix}")
            GameRegistry.addRecipe(
                ShapedOreRecipe(
                    ItemStack(sieve),
                    "L L",
                    "LLL",
                    "S S",
                    'L',
                    ItemStack(wood.log, 1, wood.logMetadata),
                    'S',
                    "stickWood",
                )
            )
        }
        if (event.side.isClient) {
            registerNeiMetadata("ooen_compressio", "compressed_sieve", SIEVE_NEI_HEIGHT)
        }
    }

    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun onLoadComplete(event: FMLLoadCompleteEvent) {
        CompressedBlocks.register()
    }
}
