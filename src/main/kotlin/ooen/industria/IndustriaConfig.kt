package ooen.industria

import com.gtnewhorizon.gtnhlib.config.SimpleGuiFactory
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.gui.GuiScreen
import ooen.core.OoenConfigScreen

@SideOnly(Side.CLIENT)
internal class IndustriaGuiFactory : SimpleGuiFactory {
    override fun mainConfigGuiClass(): Class<out GuiScreen> = IndustriaConfigScreen::class.java
}

@SideOnly(Side.CLIENT)
internal class IndustriaConfigScreen(parent: GuiScreen) :
    OoenConfigScreen(parent, "ooen_industria", "OOEN: Industria")
