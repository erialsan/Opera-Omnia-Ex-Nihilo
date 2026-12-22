package ooen.genesis

import com.gtnewhorizon.gtnhlib.config.SimpleGuiFactory
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.gui.GuiScreen
import ooen.core.OoenConfigScreen

@SideOnly(Side.CLIENT)
internal class GenesisGuiFactory : SimpleGuiFactory {
    override fun mainConfigGuiClass(): Class<out GuiScreen> = GenesisConfigScreen::class.java
}

@SideOnly(Side.CLIENT)
internal class GenesisConfigScreen(parent: GuiScreen) :
    OoenConfigScreen(parent, "ooen_genesis", "OOEN: Genesis")
