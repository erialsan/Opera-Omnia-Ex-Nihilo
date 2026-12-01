package ooen.materia

import com.gtnewhorizon.gtnhlib.config.SimpleGuiFactory
import cpw.mods.fml.client.config.GuiConfig
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.gui.GuiScreen
import net.minecraftforge.common.config.ConfigElement

@SideOnly(Side.CLIENT)
internal class MateriaGuiFactory : SimpleGuiFactory {
    override fun mainConfigGuiClass(): Class<out GuiScreen> = MateriaConfigScreen::class.java
}

@SideOnly(Side.CLIENT)
internal class MateriaConfigScreen(parent: GuiScreen) :
    GuiConfig(
        parent,
        listOf(ConfigElement<Any>(Materia.config.getCategory(MATERIALS_CATEGORY))),
        MOD_ID,
        false,
        true,
        "Materia",
    )
