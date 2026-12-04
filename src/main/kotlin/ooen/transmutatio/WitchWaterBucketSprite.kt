package ooen.transmutatio

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import java.awt.image.BufferedImage
import java.io.IOException
import javax.imageio.ImageIO
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.renderer.texture.TextureMap
import net.minecraft.client.resources.IResource
import net.minecraft.client.resources.IResourceManager
import net.minecraft.client.resources.data.AnimationMetadataSection
import net.minecraft.util.IIcon
import net.minecraft.util.ResourceLocation
import org.apache.logging.log4j.LogManager

private const val EMPTY_BUCKET_ICON = "minecraft:bucket_empty"
private val emptyBucketTexture = ResourceLocation("minecraft:textures/items/bucket_empty.png")
private val logger = LogManager.getLogger("ooen_transmutatio")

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
    ): Boolean =
        try {
            val bucket = readImage(manager.getResource(emptyBucketTexture), emptyBucketTexture)
            val fillLocation =
                ResourceLocation(
                    location.resourceDomain,
                    "textures/items/${location.resourcePath}_fill.png",
                )
            val fillResource = manager.getResource(fillLocation)
            val fill = readImage(fillResource, fillLocation)
            val animation = readAnimation(fillResource, fillLocation)
            if (fill.height % fill.width != 0 || (animation == null && fill.height != fill.width)) {
                throw IOException(
                    "Invalid dimensions for $fillLocation: ${fill.width}×${fill.height}"
                )
            }
            val frameCount = fill.height / fill.width
            val invalidFrame = animation?.frameIndexSet?.firstOrNull { it !in 0 until frameCount }
            if (invalidFrame != null) {
                throw IOException(
                    "Frame $invalidFrame is outside the $frameCount frames in $fillLocation"
                )
            }
            val size = maxOf(bucket.width, bucket.height, fill.width)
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
            if (animation != null && animation.frameCount > 0) {
                // The 1.7.10 atlas uploads index 0 and drops null slots during mipmap generation.
                val firstFrame = getFrameTextureData(animation.getFrameIndex(0))
                framesTextureData.replaceAll { it ?: firstFrame }
            }
            // Forge adds custom sprites to the atlas when the loader returns false.
            false
        } catch (exception: IOException) {
            logger.warn("Using the missing texture for {}", location, exception)
            true
        }

    private fun readImage(
        resource: IResource,
        location: ResourceLocation,
    ): BufferedImage =
        resource.inputStream.use { ImageIO.read(it) }
            ?: throw IOException("Unsupported image format for $location")

    // Legacy metadata parsing throws several runtime exception types.
    @Suppress("TooGenericExceptionCaught")
    private fun readAnimation(
        resource: IResource,
        location: ResourceLocation,
    ): AnimationMetadataSection? =
        try {
            resource.getMetadata("animation") as? AnimationMetadataSection
        } catch (exception: RuntimeException) {
            throw IOException("Invalid animation metadata for $location", exception)
        }
}
