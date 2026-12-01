package ooen.transmutatio

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.awt.image.BufferedImage
import java.io.IOException
import javax.imageio.ImageIO
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.renderer.texture.TextureMap
import net.minecraft.client.resources.IResourceManager
import net.minecraft.client.resources.data.AnimationMetadataSection
import net.minecraft.util.IIcon
import net.minecraft.util.ResourceLocation

private const val EMPTY_BUCKET_ICON = "minecraft:bucket_empty"

@SideOnly(Side.CLIENT)
internal fun registerWitchWaterBucketIcon(
    register: IIconRegister,
    name: String,
): IIcon {
    if (register !is TextureMap) return register.registerIcon(EMPTY_BUCKET_ICON)
    return register.getTextureExtry(name)
        ?: WitchWaterBucketSprite(name).also { register.setTextureEntry(name, it) }
}

@SideOnly(Side.CLIENT)
private class WitchWaterBucketSprite(name: String) : TextureAtlasSprite(name) {
    override fun hasCustomLoader(
        manager: IResourceManager,
        location: ResourceLocation,
    ): Boolean = true

    override fun load(
        manager: IResourceManager,
        location: ResourceLocation,
    ): Boolean {
        try {
            val bucket =
                manager
                    .getResource(ResourceLocation("minecraft:textures/items/bucket_empty.png"))
                    .inputStream
                    .use { ImageIO.read(it) } ?: return true
            val fillResource =
                manager.getResource(
                    ResourceLocation(
                        location.resourceDomain,
                        "textures/items/${location.resourcePath}_fill.png",
                    )
                )
            val fill = fillResource.inputStream.use { ImageIO.read(it) } ?: return true
            val animation = fillResource.getMetadata("animation") as? AnimationMetadataSection
            if (fill.height % fill.width != 0 || (animation == null && fill.height != fill.width)) {
                return true
            }
            val size = maxOf(bucket.width, bucket.height, fill.width)
            val frameCount = fill.height / fill.width
            val sprite = BufferedImage(size, size * frameCount, BufferedImage.TYPE_INT_ARGB)
            val graphics = sprite.createGraphics()
            try {
                for (frame in 0 until frameCount) {
                    graphics.drawImage(bucket, 0, frame * size, size, size, null)
                }
                graphics.drawImage(fill, 0, 0, size, sprite.height, null)
            } finally {
                graphics.dispose()
            }
            loadSprite(arrayOf(sprite), animation, false)
            // Forge adds custom sprites to the atlas when the loader returns false.
            return false
        } catch (exception: IOException) {
            return true
        }
    }
}
