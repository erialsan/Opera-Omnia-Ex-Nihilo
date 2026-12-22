package ooen.transmutatio

import com.gtnewhorizon.gtnhlib.config.SimpleGuiFactory
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.gui.GuiScreen
import ooen.core.OoenConfigScreen

@SideOnly(Side.CLIENT)
internal class TransmutatioGuiFactory : SimpleGuiFactory {
    override fun mainConfigGuiClass(): Class<out GuiScreen> = TransmutatioConfigScreen::class.java
}

@SideOnly(Side.CLIENT)
internal class TransmutatioConfigScreen(parent: GuiScreen) :
    OoenConfigScreen(parent, "ooen_transmutatio", "OOEN: Transmutatio")
