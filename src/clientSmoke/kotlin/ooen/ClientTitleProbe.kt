package ooen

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
    @Mod.EventHandler
    fun init(event: FMLInitializationEvent) {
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
