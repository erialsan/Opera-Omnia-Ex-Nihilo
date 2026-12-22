package ooen.fundamentum

import com.gtnewhorizon.gtnhlib.config.SimpleGuiFactory
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.gui.GuiScreen
import ooen.core.OoenConfigScreen

@SideOnly(Side.CLIENT)
internal class FundamentumGuiFactory : SimpleGuiFactory {
    override fun mainConfigGuiClass(): Class<out GuiScreen> = FundamentumConfigScreen::class.java
}

@SideOnly(Side.CLIENT)
internal class FundamentumConfigScreen(parent: GuiScreen) :
    OoenConfigScreen(parent, "ooen_fundamentum", "OOEN: Fundamentum")
