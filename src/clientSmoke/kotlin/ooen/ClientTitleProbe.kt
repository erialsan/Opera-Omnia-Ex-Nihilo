package ooen

import cpw.mods.fml.common.Loader
import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.event.FMLInitializationEvent
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiMainMenu
import net.minecraftforge.client.event.GuiScreenEvent
import net.minecraftforge.common.MinecraftForge
import org.apache.logging.log4j.LogManager

@Mod(
    modid = "ooen_client_smoke",
    name = "OOEN Client Startup Test",
    version = "1",
    dependencies = "required-after:ooen_fundamentum",
)
class ClientTitleProbe {
    @Suppress("UnusedParameter") // Forge dispatches the handler by its event parameter type.
    @Mod.EventHandler
    fun init(event: FMLInitializationEvent) {
        check(!Loader.isModLoaded("falsepatternlib")) {
            "The client startup test must run without the standalone FalsePatternLib mod."
        }
        for (modId in
            listOf(
                "ooen_fundamentum",
                "ooen_materia",
                "ooen_cribrum",
                "ooen_malleus",
                "ooen_transmutatio",
                "ooen_vita",
                "ooen_genesis",
                "ooen_nexus",
                "ooen_compressio",
                "ooen_industria",
            )) {
            check(Loader.isModLoaded(modId)) { "Expected OOEN module to be loaded: $modId" }
        }
        MinecraftForge.EVENT_BUS.register(this)
    }

    @SubscribeEvent
    fun afterDraw(event: GuiScreenEvent.DrawScreenEvent.Post) {
        val client = Minecraft.getMinecraft()
        if (event.gui !is GuiMainMenu || client.currentScreen !== event.gui) return
        MinecraftForge.EVENT_BUS.unregister(this)
        LogManager.getLogger("ooen_client_smoke").info("OOEN client smoke: title screen drawn")
        client.shutdown()
    }
}
