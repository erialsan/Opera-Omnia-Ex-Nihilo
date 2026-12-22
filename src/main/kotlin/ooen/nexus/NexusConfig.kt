package ooen.nexus

import com.gtnewhorizon.gtnhlib.config.SimpleGuiFactory
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.gui.GuiScreen
import ooen.core.OoenConfigScreen

@SideOnly(Side.CLIENT)
internal class NexusGuiFactory : SimpleGuiFactory {
    override fun mainConfigGuiClass(): Class<out GuiScreen> = NexusConfigScreen::class.java
}

@SideOnly(Side.CLIENT)
internal class NexusConfigScreen(parent: GuiScreen) :
    OoenConfigScreen(parent, "ooen_nexus", "OOEN: Nexus")
