package ooen.compressio

import com.gtnewhorizon.gtnhlib.config.SimpleGuiFactory
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.gui.GuiScreen
import ooen.core.OoenConfigScreen

@SideOnly(Side.CLIENT)
internal class CompressioGuiFactory : SimpleGuiFactory {
    override fun mainConfigGuiClass(): Class<out GuiScreen> = CompressioConfigScreen::class.java
}

@SideOnly(Side.CLIENT)
internal class CompressioConfigScreen(parent: GuiScreen) :
    OoenConfigScreen(parent, "ooen_compressio", "OOEN: Compressio")
