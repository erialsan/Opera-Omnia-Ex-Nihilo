package ooen.vita

import com.gtnewhorizon.gtnhlib.config.SimpleGuiFactory
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.gui.GuiScreen
import ooen.core.OoenConfigScreen

@SideOnly(Side.CLIENT)
internal class VitaGuiFactory : SimpleGuiFactory {
    override fun mainConfigGuiClass(): Class<out GuiScreen> = VitaConfigScreen::class.java
}

@SideOnly(Side.CLIENT)
internal class VitaConfigScreen(parent: GuiScreen) :
    OoenConfigScreen(parent, "ooen_vita", "OOEN: Vita")
