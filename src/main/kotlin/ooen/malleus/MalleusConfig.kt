package ooen.malleus

import com.gtnewhorizon.gtnhlib.config.SimpleGuiFactory
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.gui.GuiScreen
import ooen.core.OoenConfigScreen

@SideOnly(Side.CLIENT)
internal class MalleusGuiFactory : SimpleGuiFactory {
    override fun mainConfigGuiClass(): Class<out GuiScreen> = MalleusConfigScreen::class.java
}

@SideOnly(Side.CLIENT)
internal class MalleusConfigScreen(parent: GuiScreen) :
    OoenConfigScreen(parent, "ooen_malleus", "OOEN: Malleus")
