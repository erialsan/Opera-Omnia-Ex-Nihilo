package ooen.cribrum

import com.gtnewhorizon.gtnhlib.config.SimpleGuiFactory
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.gui.GuiScreen
import ooen.core.OoenConfigScreen

@SideOnly(Side.CLIENT)
internal class CribrumGuiFactory : SimpleGuiFactory {
    override fun mainConfigGuiClass(): Class<out GuiScreen> = CribrumConfigScreen::class.java
}

@SideOnly(Side.CLIENT)
internal class CribrumConfigScreen(parent: GuiScreen) :
    OoenConfigScreen(parent, "ooen_cribrum", "OOEN: Cribrum")
