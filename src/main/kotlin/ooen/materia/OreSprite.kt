package ooen.materia

import cpw.mods.fml.common.Loader
import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.awt.AlphaComposite
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.IOException
import javax.imageio.ImageIO
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.renderer.texture.TextureMap
import net.minecraft.client.resources.IResourceManager
import net.minecraft.util.IIcon
import net.minecraft.util.ResourceLocation
import org.apache.logging.log4j.LogManager

private val logger = LogManager.getLogger(MOD_ID)

@SideOnly(Side.CLIENT)
internal fun registerOreIcon(
    register: IIconRegister,
    metal: String,
    form: MetalForm,
    tint: Int,
    directory: String,
): IIcon {
    if (register !is TextureMap) return register.registerIcon("$MOD_ID:${form.texture}")
    val name = "$MOD_ID:${form.texture}_${metal.lowercase()}"
    val jaopcaTint =
        if (MateriaConfig.enableJaopcaIntegration && Loader.isModLoaded("jaopca")) {
            JaopcaOreColors.color(metal)
        } else {
            null
        }
    return register.getTextureExtry(name)
        ?: OreSprite(name, "textures/$directory/${form.texture}", jaopcaTint ?: tint).also {
            register.setTextureEntry(name, it)
        }
}

@SideOnly(Side.CLIENT)
private class OreSprite(
    name: String,
    private val texturePath: String,
    private val tint: Int,
) : TextureAtlasSprite(name) {
    override fun hasCustomLoader(
        manager: IResourceManager,
        location: ResourceLocation,
    ): Boolean = true

    override fun load(
        manager: IResourceManager,
        location: ResourceLocation,
    ): Boolean =
        try {
            val base = readImage(manager, "$texturePath.png")
            val template = readImage(manager, "${texturePath}_template.png")
            val size = base.width
            if (base.height != size || template.width != size || template.height != size) {
                throw IOException(
                    "Ore texture layers must be square and the same size: $texturePath"
                )
            }
            val icon = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
            val graphics = icon.createGraphics()
            try {
                graphics.drawImage(template, 0, 0, null)
                graphics.composite = AlphaComposite.SrcIn
                graphics.color = Color(tint)
                graphics.fillRect(0, 0, size, size)
                graphics.composite = AlphaComposite.DstOver
                graphics.drawImage(base, 0, 0, null)
            } finally {
                graphics.dispose()
            }
            loadSprite(arrayOf(icon), null, false)
            // Forge adds custom sprites to the atlas when the loader returns false.
            false
        } catch (exception: IOException) {
            logger.warn("Could not load ore sprite {}", location, exception)
            true
        }

    private fun readImage(
        manager: IResourceManager,
        path: String,
    ): BufferedImage {
        val resource = ResourceLocation(MOD_ID, path)
        return manager.getResource(resource).inputStream.use { ImageIO.read(it) }
            ?: throw IOException("Unsupported image format for $resource")
    }
}
