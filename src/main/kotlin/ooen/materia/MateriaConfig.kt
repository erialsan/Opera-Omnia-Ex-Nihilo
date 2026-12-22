package ooen.materia

import com.gtnewhorizon.gtnhlib.config.SimpleGuiFactory
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.gui.GuiScreen
import ooen.core.OoenConfigScreen

@SideOnly(Side.CLIENT)
internal class MateriaGuiFactory : SimpleGuiFactory {
    override fun mainConfigGuiClass(): Class<out GuiScreen> = MateriaConfigScreen::class.java
}

@SideOnly(Side.CLIENT)
internal class MateriaConfigScreen(parent: GuiScreen) :
    OoenConfigScreen(parent, MOD_ID, "OOEN: Materia")
