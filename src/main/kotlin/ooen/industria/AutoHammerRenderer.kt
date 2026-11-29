package ooen.industria

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.Minecraft
import net.minecraft.util.ResourceLocation
import net.minecraftforge.client.model.obj.WavefrontObject

@SideOnly(Side.CLIENT)
internal object AutoHammerRenderer : AutoMachineRenderer() {
    private val baseTexture =
        ResourceLocation("ooen_industria", "textures/blocks/auto_hammer_base.png")
    private val armTexture =
        ResourceLocation("ooen_industria", "textures/blocks/auto_hammer_arm.png")
    private val base by lazy {
        WavefrontObject(ResourceLocation("ooen_industria", "models/hammer_base.obj"))
    }
    private val arm by lazy {
        WavefrontObject(ResourceLocation("ooen_industria", "models/hammer_arm.obj"))
    }

    override fun renderModel() {
        val textures = Minecraft.getMinecraft().textureManager
        textures.bindTexture(baseTexture)
        base.renderAll()
        textures.bindTexture(armTexture)
        arm.renderAll()
    }
}
